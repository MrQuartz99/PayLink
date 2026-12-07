package com.paylink.integration;

/** Outcome returned by a biller adapter or callback. */
public enum BillerOutcome {
    CONFIRMED,
    REFUSED,
    ACCEPTED_PENDING,
    NO_ANSWER
}
