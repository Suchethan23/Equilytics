package com.equilytics.marketdata.live;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/** Existing market-data ADMIN-only rule applies to every snapshot request. */
@RestController
@RequestMapping("/api/market-data/live")
public class LivePilotController {
    private final ObjectProvider<LivePriceSource> pilot;
    public LivePilotController(ObjectProvider<LivePriceSource> pilot){this.pilot=pilot;}
    @GetMapping("/{id}") public LivePriceSource.Snapshot snapshot(@PathVariable long id){
        if(id<=0)throw new IllegalArgumentException("Positive stock ID required");
        var p=pilot.getIfAvailable();return p==null?new LivePriceSource.Snapshot("DISABLED",null,List.of()):p.snapshot(id);
    }
}
