package com.xebia.lms.learningdelivery.domain.shared;

/**
 * Lifecycle of an outbox event row (SDD LLD §3.2).
 */
public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED,
    DEAD
}
