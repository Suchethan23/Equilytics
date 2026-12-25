package com.equilytics.analysis.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisSettingsTest {

    @Test
    void defaults_areTheUsualSettings() {
        AnalysisSettings settings = AnalysisSettings.defaults();

        assertEquals(20, settings.smaPeriod());
        assertEquals(20, settings.emaPeriod());
        assertEquals(14, settings.rsiPeriod());
        assertEquals(12, settings.macdFast());
        assertEquals(26, settings.macdSlow());
        assertEquals(9, settings.macdSignal());
        assertEquals(10, settings.supertrendAtrPeriod());
        assertEquals(3.0, settings.supertrendFactor(), 0.0);
    }

    @Test
    void longestPeriod_ofTheDefaults_isTheMacdSlowPlusSignal() {
        assertEquals(35, AnalysisSettings.defaults().longestPeriod());
    }

    @Test
    void longestPeriod_isTheLargestOfAllIndicatorPeriods() {
        assertEquals(200, new AnalysisSettings(200, 20, 14, 12, 26, 9, 10, 3.0).longestPeriod());
        assertEquals(150, new AnalysisSettings(20, 150, 14, 12, 26, 9, 10, 3.0).longestPeriod());
        assertEquals(60, new AnalysisSettings(20, 20, 60, 12, 26, 9, 10, 3.0).longestPeriod());
        assertEquals(40, new AnalysisSettings(20, 20, 14, 12, 26, 9, 40, 3.0).longestPeriod());
    }

    @Test
    void constructor_anyPeriodBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(0, 20, 14, 12, 26, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 0, 14, 12, 26, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 0, 12, 26, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 0, 26, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 12, 0, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 12, 26, 0, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 12, 26, 9, 0, 3.0));
    }

    @Test
    void constructor_macdFastNotSmallerThanSlow_throws() {
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 26, 26, 9, 10, 3.0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 30, 26, 9, 10, 3.0));
    }

    @Test
    void constructor_factorNotPositiveOrNotFinite_throws() {
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 12, 26, 9, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new AnalysisSettings(20, 20, 14, 12, 26, 9, 10, -1.5));
        assertThrows(IllegalArgumentException.class, () ->
                new AnalysisSettings(20, 20, 14, 12, 26, 9, 10, Double.NaN));
        assertThrows(IllegalArgumentException.class, () ->
                new AnalysisSettings(20, 20, 14, 12, 26, 9, 10, Double.POSITIVE_INFINITY));
    }
}