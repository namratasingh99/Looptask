package com.looptask.common.exception;

/**
 * Thrown when a requested domain resource does not exist or is not accessible to the caller.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}

