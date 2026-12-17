package com.paylink.notifications.domain;

/** Publication status of a row in the notifications transactional outbox. */
public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED
}
