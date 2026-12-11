package com.paylink.fees.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Biller-level promotional zero-fee window (FR-16). */
public record Promotion(
        UUID id, UUID billerId, String name, Instant startsAt, Instant endsAt, boolean active) {

    public Promotion {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(billerId, "billerId must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(startsAt, "startsAt must not be null");
        Objects.requireNonNull(endsAt, "endsAt must not be null");
        if (!endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Promotion end time must be after start time");
        }
    }

    public Promotion(UUID id, UUID billerId, Instant startsAt, Instant endsAt) {
        this(id, billerId, "", startsAt, endsAt, true);
    }

    /** Returns {@code true} when this promotion is enabled and active at {@code at} (inclusive). */
    public boolean isActive(Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        return active && !at.isBefore(startsAt) && !at.isAfter(endsAt);
    }
}
