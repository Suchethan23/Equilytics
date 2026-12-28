package com.equilytics.marketdata.jobs;

import com.equilytics.instrument.StockImporter;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/** Imports new NSE listings from a trusted, operator-supplied snapshot. Never deactivates or remaps identities. */
final class InstrumentSnapshotRefresh {
    private static final Logger log=LoggerFactory.getLogger(InstrumentSnapshotRefresh.class);
    private static final int MAX_BYTES=64*1024*1024;
    private final JdbcTemplate jdbc;
    private final StockService stocks;
    private final StockImporter importer;
    private final Path path;
    private final ObjectMapper mapper=new ObjectMapper();
    InstrumentSnapshotRefresh(JdbcTemplate jdbc,StockService stocks,StockImporter importer,Path path) {
        this.jdbc=jdbc;this.stocks=stocks;this.importer=importer;this.path=path;
    }
    @Scheduled(fixedDelayString="${equilytics.engine.master-poll-ms:3600000}")
    public void refresh() {
        try {
            if (!Files.isRegularFile(path)) return;
            byte[] bytes;
            try(var in=Files.newInputStream(path)) { bytes=in.readNBytes(MAX_BYTES+1); }
            if(bytes.length>MAX_BYTES) throw new IllegalArgumentException("Snapshot exceeds limit");
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM instrument_master_runs WHERE exchange='NSE' AND snapshot_sha256=?)",Boolean.class,hash))) return;
            List<ScripEntry> all=mapper.readValue(bytes,new TypeReference<List<ScripEntry>>(){});
            List<ScripEntry> entries=all.stream().filter(Objects::nonNull).filter(e->"NSE".equals(e.exchSeg()) &&
                    (e.instrumenttype()==null||e.instrumenttype().isEmpty()) && e.symbol()!=null && e.symbol().endsWith("-EQ")).toList();
            Map<String,Stock> existing=stocks.getAllStocks(Stock.Exchange.NSE,null).stream().collect(Collectors.toMap(Stock::getSymbol,s->s));
            validate(entries,existing.values().stream().filter(Stock::isActive).count());
            Set<String> existingTokens=existing.values().stream().map(Stock::getSymbolToken).filter(Objects::nonNull).collect(Collectors.toSet());
            List<ScripEntry> additions=new ArrayList<>();
            int review=0,unchanged=0;
            for(ScripEntry e:entries) {
                Stock s=existing.get(e.name());
                if(s==null && !existingTokens.contains(e.token())) additions.add(e);
                else if(s!=null && Objects.equals(s.getSymbolToken(),e.token())) unchanged++;
                else review++;
            }
            var result=importer.importNewStocks(additions);
            jdbc.update("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed) VALUES ('NSE',?,?,?,?,?) ON CONFLICT DO NOTHING",
                    hash,result.created(),result.updated(),unchanged+result.skipped(),review+result.failed());
            log.info("NSE snapshot refresh: created={}, unchanged={}, needs review or failed={}",result.created(),unchanged,review+result.failed());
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
