package com.csvprocessor.exception;

import org.springframework.http.HttpStatus;

/**
 * Custom runtime exception for CSV validation, parsing, upload, and lookup errors.
 */
public class CsvProcessingException extends RuntimeException {

    private final HttpStatus status;

    public CsvProcessingException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
    }

    public CsvProcessingException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public CsvProcessingException(String message, Throwable cause) {
        super(message, cause);
        this.status = HttpStatus.INTERNAL_SERVER_ERROR;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
