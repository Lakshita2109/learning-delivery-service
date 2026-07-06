package com.xebia.lms.learningdelivery.interfaces.exception;

/** Thrown when a requested lesson workflow transition is not permitted. */
public class InvalidWorkflowTransitionException extends RuntimeException {
    public InvalidWorkflowTransitionException(String message) {
        super(message);
    }
}
