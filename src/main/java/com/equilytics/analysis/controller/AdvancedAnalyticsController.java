package com.equilytics.analysis.controller;

import com.equilytics.analysis.service.*;
import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/stocks/{stockId}/advanced-analysis")
public class AdvancedAnalyticsController {
    private final AnalysisService analysis;
    public AdvancedAnalyticsController(AnalysisService analysis) { this.analysis=analysis; }
    public record Result(List<AdvancedAnalytics.Point> points, boolean unfinishedBarExcluded) {}
    @GetMapping public Result analyze(@PathVariable Long stockId,
            @RequestParam(defaultValue="ONE_DAY") CandleInterval interval,
            @RequestParam(defaultValue="250") int limit) {
        if(limit<1 || limit>1000) throw new IllegalArgumentException("limit must be between 1 and 1000");
        var data=analysis.analyze(stockId,interval,limit+200,new AnalysisSettings(20,20,14,12,26,9,10,3));
        var points=AdvancedAnalytics.calculate(data.points(),interval!=CandleInterval.ONE_DAY);
        return new Result(points.subList(Math.max(0,points.size()-limit),points.size()),data.unfinishedBarExcluded());
    }
}
