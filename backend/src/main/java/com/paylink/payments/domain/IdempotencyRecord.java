package com.paylink.payments.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persisted idempotency record mapping a client {@code Idempotency-Key} to a payment (FR-10). */
public record IdempotencyRecord(
        UUID id, String idempotencyKey, String requestHash, UUID paymentId, Instant createdAt) {

    public IdempotencyRecord {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(requestHash, "requestHash must not be null");
        Objects.requireNonNull(paymentId, "paymentId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        if (idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey must not be blank");
        }
        if (requestHash.length() != 64) {
            throw new IllegalArgumentException("requestHash must be a 64-char SHA-256 hex string");
        }
    }

    public boolean matchesHash(String candidateHash) {
        return requestHash.equals(candidateHash);
    }
}
