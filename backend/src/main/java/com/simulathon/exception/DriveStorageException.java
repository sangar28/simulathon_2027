package com.simulathon.exception;

import org.springframework.http.HttpStatus;

public class DriveStorageException extends RuntimeException {

    private final HttpStatus httpStatus;
    private final boolean retryable;

    public DriveStorageException(String message, HttpStatus httpStatus, boolean retryable) {
        super(message);
        this.httpStatus = httpStatus;
        this.retryable = retryable;
    }

    public DriveStorageException(String message, HttpStatus httpStatus, boolean retryable, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
        this.retryable = retryable;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
