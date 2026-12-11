package com.paylink.fees.domain;

/** Supported fee calculation rule types stored in {@code fees.fee_rule}. */
public enum FeeType {
    FIXED,
    PERCENTAGE,
    TIERED
}
