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
    private final InstrumentIdentityGuard identityGuard;
    private final ExchangeCalendarService calendar;
    private final StockService stocks;
    private final MarketDataSyncService sync;
    private final Clock clock;
    private final boolean dailyEnabled;
    private final HistoricalRequestBudget budget;
    private final Set<Stock.Exchange> exchanges;
    MarketDataEngine(JdbcTemplate jdbc, StockService stocks,
                     MarketDataSyncService sync, Clock clock, boolean dailyEnabled, Set<Stock.Exchange> exchanges, HistoricalRequestBudget budget) {
        this.jdbc=jdbc; this.store=new JobStore(jdbc); this.identityGuard=new InstrumentIdentityGuard(jdbc); this.calendar=new ExchangeCalendarService(jdbc);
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
            Long eligible=jdbc.queryForObject("SELECT count(*) FROM stocks s WHERE exchange=? AND active AND symbol_token IS NOT NULL AND btrim(symbol_token)<>'' AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id) AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))",Long.class,exchange.name());
            Long completed=target==null?0L:jdbc.queryForObject("""
                    SELECT count(*) FROM market_data_jobs j JOIN stocks s ON s.id=j.stock_id
                    WHERE s.exchange=? AND s.active AND s.symbol_token IS NOT NULL AND btrim(s.symbol_token)<>''
                    AND j.kind='DAILY' AND j.request_date=? AND j.status='COMPLETED'
                    AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id) AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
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
    public DataFreshness freshness(long id, CandleInterval interval) {
        Stock stock=stocks.getStockById(id);
        var zone=ExchangeCalendarService.zone(stock.getExchange());
        var target=calendar.latest(stock.getExchange(),clock.instant()).orElse(null);
        // Bounded index scan; 100 is a display threshold, not proof of indicator warm-up.
        var times=jdbc.query("SELECT candle_time FROM candles WHERE stock_id=? AND candle_interval=? ORDER BY candle_time DESC LIMIT 100",
                (r,n)->r.getObject(1,OffsetDateTime.class).toInstant(),id,interval.name());
        Instant latest=times.isEmpty()?null:times.getFirst();
        // Check the actual target session, not just MAX: a newer provisional candle can hide a gap.
        String state=DataFreshness.classify(interval,latest,times.size(),100,target,zone);
        if (interval==CandleInterval.ONE_DAY && target!=null && latest!=null && !"STALE".equals(state)) {
            Instant start=target.date().atStartOfDay(zone).toInstant();
            boolean present=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM candles WHERE stock_id=? AND candle_interval='ONE_DAY' AND candle_time>=? AND candle_time<?)",
                    Boolean.class,id,JobStore.utc(start),JobStore.utc(target.date().plusDays(1).atStartOfDay(zone).toInstant())));
            if (!present) state="STALE";
            else {
                // A daily timestamp alone may be provisional. A successful post-close job is
                // evidence of a refresh, not certification of exchange/provider finality.
                boolean refreshed=Boolean.TRUE.equals(jdbc.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM daily_candle_confirmations f JOIN stocks s ON s.id=f.stock_id
                            WHERE f.stock_id=? AND f.session_date=? AND s.exchange=f.exchange AND s.active
                            AND s.symbol=f.symbol AND s.symbol_token=f.provider_token AND (s.isin IS NULL OR s.isin=f.isin)
                            AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.id<>s.id AND other.isin=f.isin))
                        OR EXISTS(SELECT 1 FROM market_data_jobs WHERE stock_id=? AND candle_interval='ONE_DAY'
                            AND status='COMPLETED' AND range_from<=? AND
                            ((kind='DAILY' AND request_date=? AND range_to>=?) OR (kind='HISTORY' AND range_to>=?)))
                        """,Boolean.class,id,target.date(),id,JobStore.utc(start),target.date(),JobStore.utc(target.close()),JobStore.utc(target.close().plus(Duration.ofHours(1)))));
                if (!refreshed) state="SESSION_UNCONFIRMED";
            }
        }
        boolean eligible=eligible(stock);
        return new DataFreshness(id,interval,state,latest,target==null?null:target.date(),target==null?null:target.close(),times.size(),100,eligible,
                eligible && ("NO_DATA".equals(state)||"STALE".equals(state)||"SESSION_UNCONFIRMED".equals(state)));
    }
    public record EnsureResult(DataFreshness coverage, MarketDataJob job) {}
    public EnsureResult ensure(long id, CandleInterval interval) {
        DataFreshness coverage=freshness(id,interval);
        if (!coverage.eligible()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Instrument is not eligible for automated data loading");
        if (!coverage.needsJob()) return new EnsureResult(coverage,null);
        if ("NO_DATA".equals(coverage.state())) return new EnsureResult(coverage,requestHistory(id,interval));
        // Same DAILY identity as the market-wide scheduler; bounded catch-up, including overlap.
        Stock stock=stocks.getStockById(id);
        Instant to=coverage.targetClose();
        Instant start=coverage.targetSession().atStartOfDay(ExchangeCalendarService.zone(stock.getExchange())).toInstant();
        Instant from=coverage.latestStored().isBefore(start)?coverage.latestStored():start;
        Instant floor=to.minus(Duration.ofDays(730));
        if (from.isBefore(floor)) from=floor;
        var job=store.enqueue(id,interval,"DAILY",coverage.targetSession(),from,to)
                .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Job changed concurrently; refresh"));
        return new EnsureResult(coverage,job);
    }
    private boolean eligible(Stock s) {
        return s.isActive() && exchanges.contains(s.getExchange()) && s.getSymbolToken()!=null && !s.getSymbolToken().isBlank()
                && !identityGuard.blocked(s);
    }
    public record MasterRun(long id,String exchange,String source,Instant importedAt,int created,int updated,int skipped,int failed) {}
    public record MasterReview(long id,Long stockId,String symbol,String observedToken,String reason) {}
    public record MasterStatus(MasterRun latest,List<MasterReview> reviews,long reviewCount) {}
    public MasterStatus masterStatus() {
        var run=jdbc.query("SELECT * FROM instrument_master_runs WHERE exchange='NSE' ORDER BY id DESC LIMIT 1",(r,n)->new MasterRun(
                r.getLong("id"),r.getString("exchange"),r.getString("source"),r.getObject("imported_at",OffsetDateTime.class).toInstant(),
                r.getInt("created"),r.getInt("updated"),r.getInt("skipped"),r.getInt("failed"))).stream().findFirst().orElse(null);
        if(run==null) return new MasterStatus(null,List.of(),0);
        var reviews=jdbc.query("SELECT * FROM instrument_master_reviews WHERE run_id=? ORDER BY id LIMIT 100",(r,n)->new MasterReview(
                r.getLong("id"),r.getObject("stock_id",Long.class),r.getString("symbol"),r.getString("observed_token"),r.getString("reason")),run.id());
        long count=jdbc.queryForObject("SELECT count(*) FROM instrument_master_reviews WHERE run_id=?",Long.class,run.id());
        return new MasterStatus(run,reviews,count);
    }
    public record OperationsStatus(List<CalendarCoverage.Status> calendars,
                                   List<InstrumentRefreshAudit.Attempt> refreshAttempts) {}
    public OperationsStatus operationsStatus() {
        Instant now=clock.instant();
        var coverage=new CalendarCoverage(jdbc);
        return new OperationsStatus(exchanges.stream().map(e->coverage.status(e,now)).toList(),
                new InstrumentRefreshAudit(jdbc).recent());
    }
    public record DailyCoverageStatus(List<DailyDataCoverage.Status> exchanges, List<DailyDataCoverage.StagedBatch> stagedBatches) {}
    public DailyCoverageStatus dailyCoverage() {
        var coverage = new DailyDataCoverage(jdbc);
        Instant now = clock.instant();
        return new DailyCoverageStatus(exchanges.stream().map(e -> coverage.status(e,
                calendar.latest(e,now).map(ExchangeCalendarService.Session::date).orElse(null))).toList(), coverage.recentStaging());
    }
    public record FinalityStatus(List<DailyDataCoverage.Finality> exchanges, List<DailyDataCoverage.Promotion> promotions) {}
    public FinalityStatus finalityStatus() {
        var coverage = new DailyDataCoverage(jdbc);
        Instant now = clock.instant();
        return new FinalityStatus(exchanges.stream().map(e -> coverage.finality(e,
                calendar.latest(e,now).map(ExchangeCalendarService.Session::date).orElse(null))).toList(), coverage.recentPromotions());
    }
    @Scheduled(fixedDelayString="${equilytics.engine.daily-poll-ms:300000}")
    public void scheduleDaily() {
        if (!dailyEnabled) return;
        Instant now=clock.instant();
        for (Stock.Exchange exchange:exchanges) calendar.latest(exchange,now).ifPresent(session->{
            if (!new CalendarCoverage(jdbc).status(exchange,now).complete()) return;
            Long eligible=jdbc.queryForObject("SELECT count(*) FROM stocks s WHERE exchange=? AND active AND symbol_token IS NOT NULL AND btrim(symbol_token)<>'' AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id) AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))",Long.class,exchange.name());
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
                    AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id) AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
                    AND NOT EXISTS (SELECT 1 FROM daily_candle_confirmations f WHERE f.stock_id=s.id AND f.session_date=?)
                    ON CONFLICT DO NOTHING
                    """,session.date(), JobStore.utc(session.date().atStartOfDay(ExchangeCalendarService.zone(exchange)).toInstant()),
                    JobStore.utc(session.close().minus(Duration.ofDays(730))), JobStore.utc(session.close()),
                    JobStore.utc(session.close().minus(Duration.ofDays(730))),JobStore.utc(session.close()),exchange.name(),session.date());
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
        } catch (com.equilytics.common.exception.ConfirmedCandleConflictException ex) {
            store.finish(job,"FAILED",null,"CONFIRMED_CANDLE_CONFLICT",clock.instant());
            log.warn("Market data job {} requires confirmed candle reconciliation",job.id());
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
