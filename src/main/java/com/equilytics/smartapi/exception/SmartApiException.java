package com.equilytics.smartapi.exception;

// Anything that goes wrong while talking to Angel One.
// Stays inside the smartapi package: the rest of the app only ever sees CandleProviderException.
public class SmartApiException extends RuntimeException {

    private final int httpStatus;      // 0 when there was no HTTP reply at all
    private final String errorCode;    // Angel One's "errorcode", or null

    public SmartApiException(String message) {
        this(message, 0, null, null);
    }

    public SmartApiException(String message, Throwable cause) {
        this(message, 0, null, cause);
    }

    public SmartApiException(String message, int httpStatus, String errorCode) {
        this(message, httpStatus, errorCode, null);
    }

    public SmartApiException(String message, int httpStatus, String errorCode, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }
}