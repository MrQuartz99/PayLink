package com.paylink.accounts;

/** Append-only ledger entry categories recorded for every wallet money movement. */
public enum LedgerEntryType {
    TOP_UP,
    HOLD,
    CAPTURE,
    HOLD_RELEASE,
    FEE_INCOME,
    COMMISSION,
    REFUND
}
