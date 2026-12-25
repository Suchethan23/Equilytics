package com.equilytics.smartapi.historical;

import com.equilytics.marketdata.entity.CandleInterval;

import java.time.Instant;
import java.util.List;

// One call to Angel One's historical endpoint. It is an interface so that
// SmartApiCandleProvider can be tested without any HTTP.
public interface CandleRowSource {

    // 'exchange' is "NSE" or "BSE". Throws SmartApiException on failure.
    List<SmartApiCandleRow> fetch(String exchange, String symbolToken, CandleInterval interval,
                                  Instant from, Instant to);
}