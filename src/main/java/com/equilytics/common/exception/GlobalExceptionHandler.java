package com.equilytics.common.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(StockNotFoundException.class)
    public ProblemDetail handleStockNotFound(
            StockNotFoundException ex) {

        return buildProblem(
                HttpStatus.NOT_FOUND,
                "Stock Not Found",
                ex.getMessage()
        );
    }

    @ExceptionHandler(DuplicateStockException.class)
    public ProblemDetail handleDuplicateStock(
            DuplicateStockException ex) {

        return buildProblem(
                HttpStatus.CONFLICT,
                "Duplicate Stock",
                ex.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException ex) {

        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Request",
                ex.getMessage()
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleInvalidJson(
            HttpMessageNotReadableException ex) {

        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Request Body",
                "Request body is missing or contains invalid JSON or values"
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {

        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Parameter",
                "Invalid value for parameter: " + ex.getName()
        );
    }

    @ExceptionHandler(ConfirmedCandleConflictException.class)
    public ProblemDetail handleConfirmedCandleConflict(ConfirmedCandleConflictException ex) {
        return buildProblem(HttpStatus.CONFLICT, "Confirmed Candle Conflict", ex.getMessage());
    }

    @ExceptionHandler({CandleProviderException.class, com.equilytics.smartapi.exception.SmartApiException.class})
    public ProblemDetail handleProvider(RuntimeException ex) {
        log.warn("Market data provider request failed ({})", ex.getClass().getSimpleName());
        return buildProblem(HttpStatus.BAD_GATEWAY, "Market Data Provider Error", "Market data provider request failed");
    }

    private ProblemDetail buildProblem(
            HttpStatus status,
            String title,
            String detail) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());

        return problem;
    }
}