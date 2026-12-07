package com.paylink.audit;

import java.time.Instant;

/** Immutable audit entry payload passed to {@link AuditService#record(AuditEntry)}. */
public record AuditEntry(
        String actor,
        String actorRole,
        String action,
        String entityType,
        String entityId,
        String reason,
        Instant occurredAt) {}
