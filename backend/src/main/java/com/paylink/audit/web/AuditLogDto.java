package com.paylink.audit.web;

import com.paylink.audit.application.AuditLogInfo;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * Web DTO for one audit log row (FR-25). {@code amount} is a 2-decimal money string for money
 * movements ({@link Money} serialises as a plain JSON string) and {@code null} for admin actions;
 * {@code reason} may be {@code null}.
 */
public record AuditLogDto(
        UUID id,
        String actor,
        String actorRole,
        String action,
        String entityType,
        String entityId,
        Money amount,
        String reason,
        Instant occurredAt) {

    public static AuditLogDto from(AuditLogInfo info) {
        return new AuditLogDto(
                info.id(),
                info.actor(),
                info.actorRole(),
                info.action(),
                info.entityType(),
                info.entityId(),
                info.amount(),
                info.reason(),
                info.occurredAt());
    }
}
