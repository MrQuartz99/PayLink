package com.paylink.audit.application;

import com.paylink.audit.persistence.AuditLogEntity;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Application-layer read model for one {@code audit.audit_log} row (FR-25). */
public record AuditLogInfo(
        UUID id,
        String actor,
        String actorRole,
        String action,
        String entityType,
        String entityId,
        Money amount,
        String reason,
        Instant occurredAt) {

    public static AuditLogInfo from(AuditLogEntity entity) {
        return new AuditLogInfo(
                entity.getId(),
                entity.getActor(),
                entity.getActorRole(),
                entity.getAction(),
                entity.getEntityType(),
                entity.getEntityId(),
                entity.getAmount() != null ? Money.of(entity.getAmount()) : null,
                entity.getReason(),
                entity.getOccurredAt());
    }
}
