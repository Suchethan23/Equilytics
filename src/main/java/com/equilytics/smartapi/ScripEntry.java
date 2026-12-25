package com.equilytics.smartapi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// One entry of Angel One's OpenAPIScripMaster.json.
// Fields we don't list (strike, expiry, freeze_qty...) are ignored.
@JsonIgnoreProperties(ignoreUnknown = true)
public record ScripEntry(
        String token,
        String symbol,
        String name,
        String instrumenttype,
        @JsonProperty("exch_seg") String exchSeg
) {
}