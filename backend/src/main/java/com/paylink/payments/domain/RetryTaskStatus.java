package com.paylink.payments.domain;

/** Lifecycle statuses for a persisted {@link RetryTask} (matching V25 CHECK constraint). */
public enum RetryTaskStatus {
    PENDING,
    DONE,
    CANCELLED,
    EXHAUSTED
}
