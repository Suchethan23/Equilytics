package com.equilytics.marketdata.provider;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.stock.entity.Stock;

import java.time.Instant;
import java.util.List;

public interface CandleProvider {

    /**
     * Fetches candles of one stock from an external data source.
     *
     * Contract:
     * - every returned candle has stockId == stock.getId() and the requested interval
     * - candles lie within [from, to] (both inclusive), in any order
     * - an empty list means "no data in that range" (weekend, holiday). It is not an error.
     * - if the data source fails, throw CandleProviderException. Never return a partial list.
     */
    List<Candle> fetchCandles(Stock stock, CandleInterval interval, Instant from, Instant to);
}