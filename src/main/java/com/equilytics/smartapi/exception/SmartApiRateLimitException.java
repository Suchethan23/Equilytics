package com.equilytics.smartapi.exception;

// Angel One refused a call because too many were made in a short time.
// Seen for real: HTTP 403 with the plain-text body "Access denied because of exceeding access rate".
public class SmartApiRateLimitException extends SmartApiException {

    public SmartApiRateLimitException(String message, int httpStatus, String errorCode) {
        super(message, httpStatus, errorCode);
    }
}