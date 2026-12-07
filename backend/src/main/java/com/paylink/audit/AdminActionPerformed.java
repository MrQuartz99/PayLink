package com.paylink.audit;

import java.time.Instant;

/** Domain event published whenever an admin or support staff member performs an audited action. */
public record AdminActionPerformed(
        String actor,
        String actorRole,
        String action,
        String entityType,
        String entityId,
        String reason,
        Instant occurredAt) {}
