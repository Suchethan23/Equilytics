package com.equilytics.marketdata.jobs;

import com.equilytics.instrument.StockImporter;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/** Adds unambiguous NSE listings; records evidence for human review, never remaps/deactivates. */
final class InstrumentSnapshotRefresh {
    private static final Logger log=LoggerFactory.getLogger(InstrumentSnapshotRefresh.class);
    private final JdbcTemplate jdbc;
    private final StockService stocks;
    private final StockImporter importer;
    private final Path path;
    private final boolean remote;
    private final TransactionTemplate auditTransaction;
    private final ObjectMapper mapper=tools.jackson.databind.json.JsonMapper.builder()
            .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final InstrumentRefreshAudit audit;
    InstrumentSnapshotRefresh(JdbcTemplate jdbc,StockService stocks,StockImporter importer,Path path,
                              boolean remote,TransactionTemplate auditTransaction) {
        this.jdbc=jdbc;this.stocks=stocks;this.importer=importer;this.path=path;
        this.remote=remote;this.auditTransaction=auditTransaction;this.audit=new InstrumentRefreshAudit(jdbc);
    }
    record Review(Long stockId,String symbol,String token,String reason) {}
    record Plan(List<ScripEntry> additions,List<Review> reviews,int unchanged) {}
    static Plan plan(List<ScripEntry> entries, List<Stock> stocks) {
        Map<String,Stock> existing=stocks.stream().collect(Collectors.toMap(Stock::getSymbol,s->s));
        Map<String,List<Stock>> byToken=stocks.stream().filter(s->s.getSymbolToken()!=null).collect(Collectors.groupingBy(Stock::getSymbolToken));
        Set<String> seen=new HashSet<>();
        List<ScripEntry> additions=new ArrayList<>(); List<Review> reviews=new ArrayList<>(); int unchanged=0;
        for(ScripEntry e:entries) {
            seen.add(e.name()); Stock s=existing.get(e.name());
            var owners=byToken.getOrDefault(e.token(),List.of());
            boolean collision=owners.stream().anyMatch(o->s==null || !Objects.equals(o.getId(),s.getId()));
            if(collision) {
                if(s!=null) reviews.add(new Review(s.getId(),e.name(),e.token(),"TOKEN_REUSED"));
                for(Stock owner:owners) if(s==null || !Objects.equals(owner.getId(),s.getId())) reviews.add(new Review(owner.getId(),e.name(),e.token(),"TOKEN_REUSED"));
            } else if(s==null) additions.add(e);
            else if(!Objects.equals(s.getSymbolToken(),e.token())) reviews.add(new Review(s.getId(),e.name(),e.token(),"TOKEN_CHANGED"));
            else if(!s.isActive()) reviews.add(new Review(s.getId(),e.name(),e.token(),"INACTIVE_PRESENT"));
            else unchanged++;
        }
        for(Stock s:stocks) if(s.isActive() && !seen.contains(s.getSymbol())) reviews.add(new Review(s.getId(),s.getSymbol(),null,"ABSENT_FROM_SNAPSHOT"));
        return new Plan(List.copyOf(additions),List.copyOf(reviews),unchanged);
    }
    @Scheduled(fixedDelayString="${equilytics.engine.master-poll-ms:3600000}")
    public void refresh() {
        // A separate session lock coordinates cooperating refresh instances. No transaction spans the download.
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (var stmt=connection.createStatement(); var rs=stmt.executeQuery("SELECT pg_try_advisory_lock(731903212)")) {
                rs.next(); if (!rs.getBoolean(1)) return null;
            }
            try { refreshLocked(); }
            finally { try (var stmt=connection.createStatement()) { stmt.execute("SELECT pg_advisory_unlock(731903212)"); } }
            return null;
        });
    }
    private void refreshLocked() {
        Instant now=Instant.now();
        audit.recover(now);
        if (remote && !audit.remoteDue(now)) return;
        if (!remote && !Files.isRegularFile(path)) return;
        long attempt=audit.start(remote,now);
        String phase="DOWNLOAD_FAILED";
        try {
            byte[] bytes;
            if(remote) bytes=RemoteInstrumentSnapshot.download();
            else {
                try(var in=Files.newInputStream(path)) { bytes=in.readNBytes(RemoteInstrumentSnapshot.MAX_BYTES+1); }
            }
            phase="VALIDATION_FAILED";
            if(bytes.length>RemoteInstrumentSnapshot.MAX_BYTES) throw new IllegalArgumentException("Snapshot exceeds limit");
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            var previous=jdbc.query("SELECT id FROM instrument_master_runs WHERE exchange='NSE' AND snapshot_sha256=?",(r,n)->r.getLong(1),hash);
            if(!previous.isEmpty()) {
                audit.finish(attempt,"UNCHANGED",null,previous.getFirst(),Instant.now());
                return;
            }
            List<ScripEntry> all=mapper.readValue(bytes,new TypeReference<List<ScripEntry>>(){});
            List<ScripEntry> entries=all.stream().filter(Objects::nonNull).filter(e->"NSE".equals(e.exchSeg()) &&
                    (e.instrumenttype()==null||e.instrumenttype().isEmpty()) && e.symbol()!=null && e.symbol().endsWith("-EQ")).toList();
            // Serialize with existing manual import within this process. No network I/O under lock.
            synchronized(importer) {
                List<Stock> existing=stocks.getAllStocks(Stock.Exchange.NSE,null);
                validate(entries,existing.stream().filter(Stock::isActive).count());
                Plan plan=plan(entries,existing);
                phase="IMPORT_FAILED";
                auditTransaction.executeWithoutResult(tx->{
                    var imported=importer.importNewStocks(plan.additions());
                    Long run=jdbc.queryForObject("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed,source) VALUES ('NSE',?,?,?,?,?,?) RETURNING id",Long.class,
                            hash,imported.created(),imported.updated(),plan.unchanged()+imported.skipped(),plan.reviews().size()+imported.failed(),remote?"ANGEL_REMOTE":"LOCAL");
                    jdbc.batchUpdate("INSERT INTO instrument_master_reviews(run_id,stock_id,symbol,observed_token,reason) VALUES (?,?,?,?,?)",plan.reviews(),500,(ps,r)->{
                        ps.setLong(1,run); ps.setObject(2,r.stockId()); ps.setString(3,r.symbol()); ps.setString(4,r.token()); ps.setString(5,r.reason());
                    });
                    // Commit accepted run, reviews and attempt together.
                    audit.finish(attempt,"ACCEPTED",null,run,Instant.now());
                    log.info("NSE snapshot refresh prepared: created={}, unchanged={}, review items={}",imported.created(),plan.unchanged(),plan.reviews().size());
                });
                log.info("NSE snapshot refresh committed (attempt {})",attempt);
            }
        } catch(Exception ex) {
            audit.finish(attempt,"REJECTED",phase,null,Instant.now());
            log.warn("Instrument snapshot refresh rejected ({}, {})",phase,ex.getClass().getSimpleName());
        }
    }
    static void validate(List<ScripEntry> entries,long activeCount) {
        if(entries.size()<1000 || entries.size()<activeCount*0.8) throw new IllegalArgumentException("Snapshot coverage too low");
        Set<String> names=new HashSet<>(),tokens=new HashSet<>();
        for(ScripEntry e:entries) {
            if(e.name()==null || !e.name().matches("[A-Z0-9&._-]{1,50}") || e.token()==null || !e.token().matches("[0-9]{1,50}") ||
                    !e.symbol().equals(e.name()+"-EQ") || !names.add(e.name()) || !tokens.add(e.token())) throw new IllegalArgumentException("Invalid or duplicate equity identity");
        }
    }
}
