package com.equilytics.smartapi.http;

// The three fields every Angel One reply carries ("Response structure" in their docs).
// Each reply record implements this, so error handling can live in one place.
public interface SmartApiResponse {

    boolean status();

    String message();

    String errorcode();
}