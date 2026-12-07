package com.paylink.payments;

/** Approved payment life-cycle states from Student Brief section 2.5. */
public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    UNKNOWN,
    COMPLETED,
    FAILED,
    REJECTED,
    REFUNDED
}
