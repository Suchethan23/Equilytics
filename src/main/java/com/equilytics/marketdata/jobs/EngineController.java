package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@RestController
@RequestMapping("/api/market-data")
public class EngineController {
    private final ObjectProvider<MarketDataEngine> engine;
    public EngineController(ObjectProvider<MarketDataEngine> engine) { this.engine=engine; }
    @GetMapping("/status") public MarketDataEngine.Status status() {
        var e=engine.getIfAvailable();
        return e==null?new MarketDataEngine.Status(false,false,Set.of(),Map.of(),List.of(),List.of(),0,0):e.status();
    }
    @PostMapping("/history/{stockId}") @ResponseStatus(HttpStatus.ACCEPTED)
    public MarketDataJob history(@PathVariable long stockId,@RequestParam CandleInterval interval) { return required().requestHistory(stockId,interval); }
    @GetMapping("/freshness/{stockId}")
    public DataFreshness freshness(@PathVariable long stockId,@RequestParam CandleInterval interval) { return required().freshness(stockId,interval); }
    @PostMapping("/ensure/{stockId}") @ResponseStatus(HttpStatus.ACCEPTED)
    public MarketDataEngine.EnsureResult ensure(@PathVariable long stockId,@RequestParam CandleInterval interval) { return required().ensure(stockId,interval); }
    @GetMapping("/instrument-status") public MarketDataEngine.MasterStatus instrumentStatus() { return required().masterStatus(); }
    @GetMapping("/operations") public MarketDataEngine.OperationsStatus operations() { return required().operationsStatus(); }
    @GetMapping("/daily-coverage") public MarketDataEngine.DailyCoverageStatus dailyCoverage() { return required().dailyCoverage(); }
    @GetMapping("/daily-finality") public MarketDataEngine.FinalityStatus finality() { return required().finalityStatus(); }
    @GetMapping("/jobs/{id}") public MarketDataJob job(@PathVariable long id) { return required().job(id); }
    private MarketDataEngine required() { var e=engine.getIfAvailable(); if(e==null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Market data engine disabled"); return e; }
}
