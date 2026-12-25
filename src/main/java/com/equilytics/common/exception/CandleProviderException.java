package com.equilytics.common.exception;

public class CandleProviderException extends RuntimeException {

    public CandleProviderException(String message) {
        super(message);
    }

    // keeps the original exception attached, so the stack trace still shows the root cause
    public CandleProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}