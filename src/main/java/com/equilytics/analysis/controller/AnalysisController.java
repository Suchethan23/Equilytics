package com.equilytics.analysis.controller;

import com.equilytics.analysis.service.AnalysisResult;
import com.equilytics.analysis.service.AnalysisService;
import com.equilytics.analysis.service.AnalysisSettings;
import com.equilytics.marketdata.entity.CandleInterval;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/stocks/{stockId}/analysis")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(
            AnalysisService analysisService) {

        this.analysisService = analysisService;
    }

    @GetMapping
    public AnalysisResult analyze(
            @PathVariable Long stockId,

            @RequestParam(defaultValue = "ONE_DAY")
            CandleInterval interval,

            @RequestParam(defaultValue = "100")
            int limit,

            @RequestParam(defaultValue = "20")
            int smaPeriod,

            @RequestParam(defaultValue = "20")
            int emaPeriod,

            @RequestParam(defaultValue = "14")
            int rsiPeriod,

            @RequestParam(defaultValue = "12")
            int macdFast,

            @RequestParam(defaultValue = "26")
            int macdSlow,

            @RequestParam(defaultValue = "9")
            int macdSignal,

            @RequestParam(defaultValue = "10")
            int supertrendAtrPeriod,

            @RequestParam(defaultValue = "3.0")
            double supertrendFactor) {

        validatePeriod(smaPeriod);
        validatePeriod(emaPeriod);
        validatePeriod(rsiPeriod);
        validatePeriod(macdFast);
        validatePeriod(macdSlow);
        validatePeriod(macdSignal);
        validatePeriod(supertrendAtrPeriod);

        AnalysisSettings settings = new AnalysisSettings(
                smaPeriod,
                emaPeriod,
                rsiPeriod,
                macdFast,
                macdSlow,
                macdSignal,
                supertrendAtrPeriod,
                supertrendFactor
        );

        return analysisService.analyze(
                stockId,
                interval,
                limit,
                settings
        );
    }

    private void validatePeriod(int period) {

        if (period < 1 || period > 1000) {
            throw new IllegalArgumentException(
                    "Indicator periods must be between 1 and 1000"
            );
        }
    }
}