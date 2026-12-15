package com.paylink.payments.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain aggregate representing a scheduled status re-query for an {@code UNKNOWN} payment at
 * configured retry intervals (default 1, 5, 15 minutes from {@code paylink.payments.retry-delays}).
 */
public final class RetryTask {

    private final UUID id;
    private final UUID paymentId;
    private final String paymentRef;
    private final String billerCode;
    private final int attempt;
    private final Instant runAt;
    private final Instant createdAt;

    private RetryTaskStatus status;
    private Instant updatedAt;

    private RetryTask(
            UUID id,
            UUID paymentId,
            String paymentRef,
            String billerCode,
            int attempt,
            Instant runAt,
            RetryTaskStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.paymentId = Objects.requireNonNull(paymentId, "paymentId must not be null");
        this.paymentRef = Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        this.billerCode = Objects.requireNonNull(billerCode, "billerCode must not be null");
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be at least 1: " + attempt);
        }
        this.attempt = attempt;
        this.runAt = Objects.requireNonNull(runAt, "runAt must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public static RetryTask scheduleFirst(
            UUID paymentId,
            String paymentRef,
            String billerCode,
            List<Duration> retryDelays,
            Instant now) {
        Objects.requireNonNull(retryDelays, "retryDelays must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (retryDelays.isEmpty()) {
            throw new IllegalArgumentException("retryDelays must not be empty");
        }
        Duration firstDelay = retryDelays.getFirst();
        return new RetryTask(
                UUID.randomUUID(),
                paymentId,
                paymentRef,
                billerCode,
                1,
                now.plus(firstDelay),
                RetryTaskStatus.PENDING,
                now,
                now);
    }

    public static RetryTask reconstitute(
            UUID id,
            UUID paymentId,
            String paymentRef,
            String billerCode,
            int attempt,
            Instant runAt,
            RetryTaskStatus status,
            Instant createdAt,
            Instant updatedAt) {
        return new RetryTask(
                id,
                paymentId,
                paymentRef,
                billerCode,
                attempt,
                runAt,
                status,
                createdAt,
                updatedAt);
    }

    public boolean isDue(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return status == RetryTaskStatus.PENDING && !runAt.isAfter(now);
    }

    /**
     * Completes this attempt when the biller still gave no answer: schedules the next attempt if
     * another configured delay remains, or marks this task {@link RetryTaskStatus#EXHAUSTED} so the
     * payment stays {@code UNKNOWN} for nightly reconciliation.
     */
    public Optional<RetryTask> advanceAfterNoAnswer(List<Duration> retryDelays, Instant now) {
        Objects.requireNonNull(retryDelays, "retryDelays must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (attempt < retryDelays.size()) {
            this.status = RetryTaskStatus.DONE;
            this.updatedAt = now;
            Duration nextDelay = retryDelays.get(attempt);
            return Optional.of(
                    new RetryTask(
                            UUID.randomUUID(),
                            paymentId,
                            paymentRef,
                            billerCode,
                            attempt + 1,
                            now.plus(nextDelay),
                            RetryTaskStatus.PENDING,
                            now,
                            now));
        }
        this.status = RetryTaskStatus.EXHAUSTED;
        this.updatedAt = now;
        return Optional.empty();
    }

    public void markDone(Instant now) {
        this.status = RetryTaskStatus.DONE;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public void markCancelled(Instant now) {
        this.status = RetryTaskStatus.CANCELLED;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public UUID id() {
        return id;
    }

    public UUID paymentId() {
        return paymentId;
    }

    public String paymentRef() {
        return paymentRef;
    }

    public String billerCode() {
        return billerCode;
    }

    public int attempt() {
        return attempt;
    }

    public Instant runAt() {
        return runAt;
    }

    public RetryTaskStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
