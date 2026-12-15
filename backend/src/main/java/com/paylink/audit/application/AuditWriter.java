package com.paylink.audit.application;

import com.paylink.audit.AuditEntry;
import com.paylink.shared.Money;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The only writer of {@code audit.audit_log} rows (plan F1). Module-internal on purpose (it lives
 * in the {@code audit.application} sub-package, outside the module's public API in {@code
 * com.paylink.audit}, so other modules cannot import it): the public {@link
 * com.paylink.audit.AuditService} API records an {@link AuditEntry} (which has no amount field, and
 * other modules compile against it), while this writer additionally accepts the money amount so
 * {@code MoneyMoved} rows can carry it without changing the public record.
 *
 * <p>Insert-only by construction: the single SQL statement is an {@code INSERT} with a fresh random
 * UUID id. There is deliberately no update or delete anywhere in this class.
 */
@Component
public class AuditWriter {

    private final JdbcTemplate jdbcTemplate;

    public AuditWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Inserts one audit row for {@code entry}; {@code amountOrNull} is set for money movements. */
    public void write(AuditEntry entry, Money amountOrNull) {
        Objects.requireNonNull(entry, "entry must not be null");
        Instant occurredAt = entry.occurredAt() != null ? entry.occurredAt() : Instant.now();
        jdbcTemplate.update(
                "INSERT INTO audit.audit_log"
                        + " (id, actor, actor_role, action, entity_type, entity_id, amount, reason,"
                        + " occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                entry.actor(),
                entry.actorRole(),
                entry.action(),
                entry.entityType(),
                entry.entityId(),
                amountOrNull != null ? amountOrNull.amount() : null,
                entry.reason(),
                Timestamp.from(occurredAt));
    }
}
