package com.paylink.audit;

import com.paylink.TestcontainersConfiguration;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Runs {@link AuditServiceContract} against the real JDBC service, reading the rows back from
 * {@code audit.audit_log} (reading tables in a test is allowed; production code must not cross
 * module tables). Only {@code CONTRACT_} actions are returned, so rows written by other tests in
 * the shared database do not leak in.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuditApplicationServiceContractTest extends AuditServiceContract {

    @Autowired private AuditService auditService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    protected AuditService service() {
        return auditService;
    }

    @Override
    protected List<AuditEntry> fetchRecorded(String prefix) {
        return jdbcTemplate.query(
                "SELECT actor, actor_role, action, entity_type, entity_id, reason, occurred_at"
                        + " FROM audit.audit_log WHERE action LIKE ?"
                        + " ORDER BY occurred_at ASC",
                new Object[] {prefix + "%"},
                (rows, rowNum) ->
                        new AuditEntry(
                                rows.getString("actor"),
                                rows.getString("actor_role"),
                                rows.getString("action"),
                                rows.getString("entity_type"),
                                rows.getString("entity_id"),
                                rows.getString("reason"),
                                toInstant(rows.getObject("occurred_at"))));
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof java.time.OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        return Instant.parse(value.toString());
    }
}
