package com.paylink.integration;

import java.time.Instant;

/**
 * Domain event published by {@code integration} when an asynchronous biller callback or batch
 * status update arrives, consumed by {@code payments}.
 */
public record BillerResultReceived(
        String paymentRef,
        String billerCode,
        BillerOutcome outcome,
        String billerReference,
        String errorCode,
        String message,
        Instant receivedAt) {}
