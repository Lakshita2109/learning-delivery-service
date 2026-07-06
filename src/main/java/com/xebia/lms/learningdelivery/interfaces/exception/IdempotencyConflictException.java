package com.xebia.lms.learningdelivery.interfaces.exception;

/**
 * Thrown when an Idempotency-Key is reused with a different request payload,
 * indicating the client may have a bug (SDD LLD §3.6).
 */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String message) {
        super(message);
    }
}
