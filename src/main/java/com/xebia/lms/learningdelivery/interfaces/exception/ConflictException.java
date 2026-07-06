package com.xebia.lms.learningdelivery.interfaces.exception;

/** Thrown when an operation would create a duplicate or violate a uniqueness constraint. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
