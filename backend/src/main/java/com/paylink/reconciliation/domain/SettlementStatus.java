package com.paylink.reconciliation.domain;

/** Status values reported in a biller's nightly settlement CSV (docs/billers/*.md section 7). */
public enum SettlementStatus {
    SETTLED,
    FAILED
}
