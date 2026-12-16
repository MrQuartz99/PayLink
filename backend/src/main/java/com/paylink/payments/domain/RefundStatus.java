package com.paylink.payments.domain;

/** Lifecycle statuses for a customer refund request on a COMPLETED payment (FR-27 / V24). */
public enum RefundStatus {
    PENDING,
    APPROVED,
    DECLINED
}
