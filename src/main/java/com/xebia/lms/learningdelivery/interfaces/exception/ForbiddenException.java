package com.xebia.lms.learningdelivery.interfaces.exception;

/** Thrown when the authenticated caller lacks permission for an operation. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
    public ForbiddenException() {
        super("You do not have permission to perform this operation.");
    }
}
