package com.xebia.lms.learningdelivery.interfaces.exception;

/** Thrown when the enrollment check call to the Course Service fails (circuit open, timeout, etc.). */
public class EnrollmentCheckException extends RuntimeException {
    public EnrollmentCheckException(String message) {
        super(message);
    }
    public EnrollmentCheckException(String message, Throwable cause) {
        super(message, cause);
    }
}
