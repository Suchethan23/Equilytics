package com.equilytics.smartapi.live;

import com.equilytics.marketdata.live.ObservedBars;
import com.equilytics.marketdata.live.LivePriceSource;
import com.equilytics.marketdata.jobs.InstrumentIdentityGuard;
import com.equilytics.smartapi.auth.SmartApiCredentials;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Single operator-selected NSE instrument, one socket, bounded retries, no database candle writes. */
public final class SmartApiLivePilot implements LivePriceSource, AutoCloseable {
    private static final URI ENDPOINT=URI.create("wss://smartapisocket.angelone.in/smart-stream");
    private static final ZoneId IST=ZoneId.of("Asia/Kolkata");
    private final StockService stocks;
    private final InstrumentIdentityGuard guard;
    private final JdbcTemplate jdbc;
    private final SmartApiCredentials credentials;
    private final SmartApiSessionManager sessions;
    private final Clock clock;
    private final long id;
    private final LocalDate day;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"eq-live-pilot");t.setDaemon(true);return t;});
    private volatile Feed feed;
    private volatile String state="WAITING";
    private volatile WebSocket socket;
    private final AtomicBoolean closed=new AtomicBoolean();
    private Instant retryAt=Instant.MIN, heartbeat=Instant.MIN;
    private int attempts;
    private String pinnedToken;
    public SmartApiLivePilot(StockService stocks,InstrumentIdentityGuard guard,JdbcTemplate jdbc,SmartApiCredentials credentials,
                            SmartApiSessionManager sessions,Clock clock,long id,LocalDate day){
        if(id<=0)throw new IllegalArgumentException("Positive pilot stock ID required");
        this.stocks=stocks;this.guard=guard;this.jdbc=jdbc;this.credentials=credentials;this.sessions=sessions;this.clock=clock;this.id=id;this.day=day;
    }
    public void start(){worker.scheduleWithFixedDelay(this::step,0,5,TimeUnit.SECONDS);}
    private boolean allowed(Instant now){
        var local=now.atZone(IST);
        if(!day.equals(local.toLocalDate()) || local.toLocalTime().isBefore(LocalTime.of(9,15)) || !local.toLocalTime().isBefore(LocalTime.of(15,30)))return false;
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM exchange_calendar_days d JOIN exchange_sessions s USING(exchange,session_date)
                WHERE d.exchange='NSE' AND d.session_date=? AND d.trading_day AND d.closes_at=s.closes_at
                AND d.verified_at BETWEEN ? AND ? AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date
                AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::time IN (TIME '15:30',TIME '16:00'))
                """,Boolean.class,day,OffsetDateTime.ofInstant(now.minus(Duration.ofDays(30)),ZoneOffset.UTC),OffsetDateTime.ofInstant(now,ZoneOffset.UTC)));
    }
    private String token(){
        Stock s=stocks.getStockById(id);
        if(s.getExchange()!=Stock.Exchange.NSE || !s.isActive() || s.getSymbolToken()==null || !s.getSymbolToken().matches("[0-9]{1,25}") || guard.blocked(s))throw new IllegalStateException("Pilot identity unavailable");
        return s.getSymbolToken();
    }
    private void step(){
        if(closed.get())return;
        try {
            Instant now=clock.instant();
            if(!allowed(now)){disconnect("SESSION_NOT_VERIFIED_OR_CLOSED");return;}
            String token=token();
            if(pinnedToken==null)pinnedToken=token;
            if(!pinnedToken.equals(token)){disconnect("IDENTITY_CHANGED_RESTART_REQUIRED");attempts=3;return;}
            Feed f=feed;
            if(f!=null && (!token.equals(f.token) || f.failed || Duration.between(f.lastMessage,now).compareTo(Duration.ofSeconds(65))>0)){
                disconnect("RECONNECT_WAIT");retryAt=now.plusSeconds(60);return;
            }
            if(socket==null){
                if(attempts>=3){state="RESTART_REQUIRED";return;}
                if(now.isBefore(retryAt))return;
                attempts++;state="CONNECTING";
                var session=sessions.getSession();
                f=new Feed(token,now);
                WebSocket ws=http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10))
                    .header("Authorization",session.jwtToken()).header("x-api-key",credentials.apiKey())
                    .header("x-client-code",credentials.clientCode()).header("x-feed-token",session.feedToken())
                    .buildAsync(ENDPOINT,f).orTimeout(12,TimeUnit.SECONDS).join();
                synchronized(this){
                    if(closed.get()){ws.abort();return;}
                    socket=ws;feed=f;
                }
                ws.sendText("{\"correlationID\":\"eqpilot001\",\"action\":1,\"params\":{\"mode\":1,\"tokenList\":[{\"exchangeType\":1,\"tokens\":[\""+token+"\"]}]}}",true).orTimeout(5,TimeUnit.SECONDS).join();
                heartbeat=now;state="CONNECTED";
            } else if(Duration.between(heartbeat,now).compareTo(Duration.ofSeconds(25))>=0){
                socket.sendText("ping",true).orTimeout(5,TimeUnit.SECONDS).join();heartbeat=now;
            }
        } catch(RuntimeException ex){ // Never log provider exceptions or headers.
            disconnect("RECONNECT_WAIT");retryAt=clock.instant().plusSeconds(60);
        }
    }
    private synchronized void disconnect(String reason){
        state=reason;feed=null;WebSocket ws=socket;socket=null;if(ws!=null)ws.abort();
    }
    @Override public Snapshot snapshot(long stockId){
        if(stockId!=id)return new Snapshot("NOT_SELECTED",null,List.of());
        Feed f=feed;Instant now=clock.instant();
        if(f==null || f.failed || !"CONNECTED".equals(state))return new Snapshot(f!=null && f.failed?"DISCONNECTED":state,null,List.of());
        // Recheck on every read, including after a lifecycle or calendar change.
        try{if(!allowed(now)||!token().equals(f.token))return new Snapshot("SESSION_OR_IDENTITY_BLOCKED",null,List.of());}
        catch(RuntimeException ex){return new Snapshot("SESSION_OR_IDENTITY_BLOCKED",null,List.of());}
        Instant last=f.bars.last();
        if(last==null)return new Snapshot("WAITING_FOR_TICKS",null,List.of());
        if(f!=feed || f.failed || closed.get())return new Snapshot("DISCONNECTED",null,List.of());
        return new Snapshot(Duration.between(last,now).compareTo(Duration.ofSeconds(60))>0?"STALE":"OBSERVED",last,f.bars.snapshot());
    }
    @Override public void close(){closed.set(true);worker.shutdownNow();disconnect("STOPPED");http.shutdownNow();}
    private final class Feed implements WebSocket.Listener {
        final String token;final ObservedBars bars=new ObservedBars();
        volatile boolean failed;volatile Instant lastMessage;
        private final ByteBuffer packet=ByteBuffer.allocate(51);
        private final StringBuilder text=new StringBuilder();
        Feed(String token,Instant now){this.token=token;lastMessage=now;}
        @Override public void onOpen(WebSocket ws){ws.request(1);}
        @Override public CompletionStage<?> onBinary(WebSocket ws,ByteBuffer data,boolean last){
            try{
                if(data.remaining()>packet.remaining())throw new IllegalArgumentException();packet.put(data);
                if(last){
                    var p=LtpPacket.decode(java.util.Arrays.copyOf(packet.array(),packet.position()));packet.clear();
                    Instant now=clock.instant();var local=p.timestamp().atZone(IST);
                    if(!token.equals(p.token()))throw new IllegalArgumentException();
                    if(!closed.get() && day.equals(local.toLocalDate()) && !local.toLocalTime().isBefore(LocalTime.of(9,15)) && local.toLocalTime().isBefore(LocalTime.of(15,30))
                        && !p.timestamp().isAfter(now) && !p.timestamp().isBefore(now.minusSeconds(60)))bars.accept(p.timestamp(),p.sequence(),p.price());
                    lastMessage=now;
                }
                ws.request(1);
            }catch(RuntimeException ex){failed=true;ws.abort();}
            return CompletableFuture.completedFuture(null);
        }
        @Override public CompletionStage<?> onText(WebSocket ws,CharSequence data,boolean last){
            if(data.length()>1024-text.length()){failed=true;ws.abort();return CompletableFuture.completedFuture(null);}
            text.append(data);
            if(last){if(!"pong".contentEquals(text)){failed=true;ws.abort();return CompletableFuture.completedFuture(null);}text.setLength(0);lastMessage=clock.instant();}
            ws.request(1);return CompletableFuture.completedFuture(null);
        }
        @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason){failed=true;return CompletableFuture.completedFuture(null);}
        @Override public void onError(WebSocket ws,Throwable error){failed=true;}
    }
}
