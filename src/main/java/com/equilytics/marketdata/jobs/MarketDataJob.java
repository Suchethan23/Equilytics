package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.entity.CandleInterval;
import java.time.Instant;
import java.time.LocalDate;

public record MarketDataJob(long id, long stockId, CandleInterval interval, String kind,
                            LocalDate requestDate, Instant from, Instant to, String status,
                            int attempts, Instant updatedAt, Integer candlesFetched, String errorCode) {}
