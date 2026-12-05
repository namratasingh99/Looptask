package com.looptask.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a client request violates a business rule (for example, duplicate application or invalid state transition).
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(String message) {
        this(message, HttpStatus.BAD_REQUEST);
    }

    public BusinessException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}

