package com.equilytics.marketdata.jobs;

import com.equilytics.instrument.StockImporter;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private java.time.LocalDate lastRemoteSuccess;
    InstrumentSnapshotRefresh(JdbcTemplate jdbc,StockService stocks,StockImporter importer,Path path,
                              boolean remote,TransactionTemplate auditTransaction) {
        this.jdbc=jdbc;this.stocks=stocks;this.importer=importer;this.path=path;
        this.remote=remote;this.auditTransaction=auditTransaction;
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
        try {
            var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
            if(remote && today.equals(lastRemoteSuccess)) return;
            byte[] bytes;
            if(remote) bytes=RemoteInstrumentSnapshot.download();
            else {
                if (!Files.isRegularFile(path)) return;
                try(var in=Files.newInputStream(path)) { bytes=in.readNBytes(RemoteInstrumentSnapshot.MAX_BYTES+1); }
            }
            if(bytes.length>RemoteInstrumentSnapshot.MAX_BYTES) throw new IllegalArgumentException("Snapshot exceeds limit");
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM instrument_master_runs WHERE exchange='NSE' AND snapshot_sha256=?)",Boolean.class,hash))) {
                if(remote) lastRemoteSuccess=today;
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
                var result=auditTransaction.execute(tx->{
                    var imported=importer.importNewStocks(plan.additions());
                    Long run=jdbc.queryForObject("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed,source) VALUES ('NSE',?,?,?,?,?,?) RETURNING id",Long.class,
                            hash,imported.created(),imported.updated(),plan.unchanged()+imported.skipped(),plan.reviews().size()+imported.failed(),remote?"ANGEL_REMOTE":"LOCAL");
                    jdbc.batchUpdate("INSERT INTO instrument_master_reviews(run_id,stock_id,symbol,observed_token,reason) VALUES (?,?,?,?,?)",plan.reviews(),500,(ps,r)->{
                        ps.setLong(1,run); ps.setObject(2,r.stockId()); ps.setString(3,r.symbol()); ps.setString(4,r.token()); ps.setString(5,r.reason());
                    });
                    return imported;
                });
                if(remote) lastRemoteSuccess=today;
                log.info("NSE snapshot refresh: created={}, unchanged={}, review items={}",result.created(),plan.unchanged(),plan.reviews().size());
            }
        } catch(Exception ex) { log.warn("Instrument snapshot refresh rejected ({})",ex.getClass().getSimpleName()); }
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
