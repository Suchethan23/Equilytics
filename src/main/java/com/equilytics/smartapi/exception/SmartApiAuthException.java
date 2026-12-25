package com.equilytics.smartapi.exception;

// Login failed, or the session is no longer valid.
public class SmartApiAuthException extends SmartApiException {

    public SmartApiAuthException(String message) {
        super(message);
    }

    public SmartApiAuthException(String message, int httpStatus, String errorCode, Throwable cause) {
        super(message, httpStatus, errorCode, cause);
    }
}