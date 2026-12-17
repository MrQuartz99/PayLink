package com.paylink.reconciliation;

/** Classification of discrepancies detected during settlement reconciliation (FR-26). */
public enum DifferenceType {
    MISSING_IN_PAYLINK,
    MISSING_IN_SETTLEMENT,
    STATUS_MISMATCH,
    AMOUNT_MISMATCH
}
