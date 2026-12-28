package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.service.MarketDataSyncService;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import com.equilytics.smartapi.exception.SmartApiAuthException;
import com.equilytics.smartapi.http.HistoricalRequestBudget;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.*;
import java.util.*;

public final class MarketDataEngine {
    private static final Logger log = LoggerFactory.getLogger(MarketDataEngine.class);
    private final JdbcTemplate jdbc;
    private final JobStore store;
    private final ExchangeCalendarService calendar;
    private final StockService stocks;
    private final MarketDataSyncService sync;
    private final Clock clock;
    private final boolean dailyEnabled;
    private final HistoricalRequestBudget budget;
    private final Set<Stock.Exchange> exchanges;
    MarketDataEngine(JdbcTemplate jdbc, StockService stocks,
                     MarketDataSyncService sync, Clock clock, boolean dailyEnabled, Set<Stock.Exchange> exchanges, HistoricalRequestBudget budget) {
        this.jdbc=jdbc; this.store=new JobStore(jdbc); this.calendar=new ExchangeCalendarService(jdbc);
        this.stocks=stocks; this.sync=sync; this.clock=clock;
        this.dailyEnabled=dailyEnabled; this.exchanges=Set.copyOf(exchanges); this.budget=budget;
    }
    public record Status(boolean enabled, boolean dailyEnabled, Set<Stock.Exchange> exchanges,
                         Map<String,Long> counts, List<MarketDataJob> recent, List<Coverage> coverage, int historicalRequestsUsed, int historicalRequestLimit) {}
    public record Coverage(Stock.Exchange exchange, LocalDate targetSession, long eligible, long completed, boolean budgetSufficientForMinimum) {}
    public Status status() {
        List<Coverage> coverage=new ArrayList<>();
        for (Stock.Exchange exchange:exchanges) {
            LocalDate target=calendar.latest(exchange,clock.instant()).map(ExchangeCalendarService.Session::date).orElse(null);
            Long eligible=jdbc.queryForObject("SELECT count(*) FROM stocks WHERE exchange=? AND active AND symbol_token IS NOT NULL AND btrim(symbol_token)<>''",Long.class,exchange.name());
            Long completed=target==null?0L:jdbc.queryForObject("""
                    SELECT count(*) FROM market_data_jobs j JOIN stocks s ON s.id=j.stock_id
                    WHERE s.exchange=? AND s.active AND s.symbol_token IS NOT NULL AND btrim(s.symbol_token)<>''
                    AND j.kind='DAILY' AND j.request_date=? AND j.status='COMPLETED'
                    """,Long.class,exchange.name(),target);
            coverage.add(new Coverage(exchange,target,eligible,completed,budget.limit()>=eligible));
        }
        return new Status(true,dailyEnabled,exchanges,store.counts(),store.recent(),coverage,budget.used(),budget.limit());
    }
    public MarketDataJob job(long id) { return store.find(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Job not found")); }
    public MarketDataJob requestHistory(long id, CandleInterval interval) {
        Stock stock=stocks.getStockById(id);
        if (!eligible(stock)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Instrument is not eligible for automated data loading");
        Instant now=clock.instant();
        LocalDate date=now.atZone(ExchangeCalendarService.zone(stock.getExchange())).toLocalDate();
        // Bounded fixed range, at most one history job per instrument/interval/day.
        Instant from=now.minus(Duration.ofDays(interval==CandleInterval.ONE_DAY?730:14));
        return store.enqueue(id,interval,"HISTORY",date,from,now)
                .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Job changed concurrently; refresh"));
    }
    private boolean eligible(Stock s) { return s.isActive() && exchanges.contains(s.getExchange()) && s.getSymbolToken()!=null && !s.getSymbolToken().isBlank(); }
    @Scheduled(fixedDelayString="${equilytics.engine.daily-poll-ms:300000}")
    public void scheduleDaily() {
        if (!dailyEnabled) return;
        Instant now=clock.instant();
        for (Stock.Exchange exchange:exchanges) calendar.latest(exchange,now).ifPresent(session->{
            Long eligible=jdbc.queryForObject("SELECT count(*) FROM stocks WHERE exchange=? AND active AND symbol_token IS NOT NULL AND btrim(symbol_token)<>''",Long.class,exchange.name());
            // A full daily run requires at least one request per eligible listing. Do not create an impossible backlog.
            if (budget.limit()<eligible) return;
            // A newer session catches up from stored history; don't spend quota on stale queued daily targets.
            jdbc.update("""
                    UPDATE market_data_jobs j SET status='SUPERSEDED',error_code='NEWER_SESSION',updated_at=now()
                    FROM stocks s WHERE s.id=j.stock_id AND s.exchange=? AND j.kind='DAILY'
                    AND j.request_date<? AND j.status IN ('PENDING','RETRY')
                    """,exchange.name(),session.date());
            // Set-based enqueue: one job per eligible stock and confirmed session, no per-user provider calls.
            jdbc.update("""
                    INSERT INTO market_data_jobs(stock_id,candle_interval,kind,request_date,range_from,range_to,status)
                    SELECT s.id,'ONE_DAY','DAILY',?,
                      LEAST(?,GREATEST(?,COALESCE((SELECT max(c.candle_time) FROM candles c
                          WHERE c.stock_id=s.id AND c.candle_interval='ONE_DAY' AND c.candle_time<=?),?))),?, 'PENDING'
                    FROM stocks s WHERE s.exchange=? AND s.active AND s.symbol_token IS NOT NULL AND btrim(s.symbol_token)<>''
                    ON CONFLICT DO NOTHING
                    """,session.date(), JobStore.utc(session.date().atStartOfDay(ExchangeCalendarService.zone(exchange)).toInstant()),
                    JobStore.utc(session.close().minus(Duration.ofDays(730))), JobStore.utc(session.close()),
                    JobStore.utc(session.close().minus(Duration.ofDays(730))),JobStore.utc(session.close()),exchange.name());
        });
    }
    @Scheduled(fixedDelayString="${equilytics.engine.worker-delay-ms:2000}")
    public void work() {
        // Session lock held on a dedicated borrowed connection; queue and candle writes use other connections.
        // Only one worker across cooperating instances; local single-instance deployment is the supported mode.
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (var stmt=connection.createStatement(); var rs=stmt.executeQuery("SELECT pg_try_advisory_lock(731903211)")) {
                rs.next(); if (!rs.getBoolean(1)) return null;
            }
            try { store.recover(); if (!store.providerPaused() && budget.available()) store.claim().ifPresent(this::run); }
            finally { try (var stmt=connection.createStatement()) { stmt.execute("SELECT pg_advisory_unlock(731903211)"); } }
            return null;
        });
    }
    private void run(MarketDataJob job) {
        try {
            Stock stock=stocks.getStockById(job.stockId());
            if (!eligible(stock)) { store.finish(job,"FAILED",null,"INELIGIBLE",clock.instant()); return; }
            int n;
            if (job.kind().equals("DAILY")) {
                n=sync.backfillDailyThrough(job.stockId(),job.from(),job.to(),job.requestDate(),ExchangeCalendarService.zone(stock.getExchange()));
            } else n=sync.backfillStock(job.stockId(),job.interval(),job.from(),job.to());
            store.finish(job,n==0?"NO_DATA":"COMPLETED",n,n==0?"NO_PROVIDER_DATA":null,clock.instant());
        } catch (RuntimeException ex) {
            for (Throwable t=ex;t!=null;t=t.getCause()) if(t instanceof HistoricalRequestBudget.Exhausted) {
                store.deferForBudget(job,budget.nextReset()); return;
            }
            boolean auth=false;
            for (Throwable t=ex;t!=null;t=t.getCause()) if (t instanceof SmartApiAuthException) {auth=true;break;}
            boolean retry=job.attempts()<JobStore.MAX_ATTEMPTS && !(ex instanceof IllegalArgumentException || ex instanceof IllegalStateException);
            String code=auth?"PROVIDER_AUTH": "SYNC_FAILED";
            long seconds=auth?1800:60L*job.attempts()+java.util.concurrent.ThreadLocalRandom.current().nextInt(30);
            store.finish(job,retry?"RETRY":"FAILED",null,code,clock.instant().plusSeconds(seconds));
            log.warn("Market data job {} ended with {} ({})",job.id(),code,ex.getClass().getSimpleName());
        }
    }
}
