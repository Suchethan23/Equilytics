package com.equilytics.smartapi.quote;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

// One live quote. Fields Angel One did not send stay null.
// Angel One's "close" is the previous session's close (netChange = ltp - close), hence the name.
@JsonIgnoreProperties(ignoreUnknown = true)
public record SmartApiQuote(String exchange, String tradingSymbol, String symbolToken,
                            BigDecimal ltp, BigDecimal open, BigDecimal high,
                            BigDecimal low,
                            @JsonProperty("close") BigDecimal previousClose,
                            BigDecimal percentChange, BigDecimal tradeVolume,
                            String exchFeedTime) {
}