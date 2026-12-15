package com.paylink.audit.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.audit.AuditEntry;
import com.paylink.audit.application.AuditWriter;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FR-25 read endpoint: filters, inclusive UTC day range, newest-first order, paging and role
 * enforcement. Every test seeds rows under a unique actor, because {@code audit_log} is append-only
 * and the database is shared between tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuditLogApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AuditWriter auditWriter;

    private record Seeded(String actor, String entityPrefix) {}

    private Seeded seedFourRows() {
        String token = UUID.randomUUID().toString().substring(0, 8);
        String actor = "tester-" + token;
        String entityPrefix = "ENT-" + token;
        write(
                actor,
                "TEST_ONE",
                "BILLER",
                entityPrefix + "-1",
                "12.50",
                "first",
                Instant.parse("2026-03-01T10:00:00Z"));
        write(
                actor,
                "TEST_TWO",
                "BILLER",
                entityPrefix + "-1",
                null,
                null,
                Instant.parse("2026-03-01T11:00:00Z"));
        write(
                actor,
                "TEST_ONE",
                "SERVICE",
                entityPrefix + "-2",
                "5.00",
                "third",
                Instant.parse("2026-03-02T09:00:00Z"));
        write(
                actor,
                "TEST_ONE",
                "BILLER",
                entityPrefix + "-3",
                "7.25",
                "fourth",
                Instant.parse("2026-03-03T08:00:00Z"));
        return new Seeded(actor, entityPrefix);
    }

    private void write(
            String actor,
            String action,
            String entityType,
            String entityId,
            String amount,
            String reason,
            Instant occurredAt) {
        auditWriter.write(
                new AuditEntry(actor, "ADMIN", action, entityType, entityId, reason, occurredAt),
                amount != null ? Money.of(amount) : null);
    }

    @Test
    void filtersCombineAndResultsComeNewestFirst() throws Exception {
        Seeded seeded = seedFourRows();

        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor=" + seeded.actor())
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[0].action").value("TEST_ONE"))
                .andExpect(jsonPath("$.items[0].entityId").value(seeded.entityPrefix() + "-3"))
                .andExpect(jsonPath("$.items[0].amount").value("7.25"))
                .andExpect(jsonPath("$.items[3].amount").value("12.50"))
                .andExpect(jsonPath("$.items[3].reason").value("first"))
                .andExpect(jsonPath("$.items[2].amount").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.items[2].reason").value(Matchers.nullValue()));

        // Exact-match filters, one by one and combined.
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor=" + seeded.actor() + "&action=TEST_TWO")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].entityId").value(seeded.entityPrefix() + "-1"));
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor="
                                        + seeded.actor()
                                        + "&entityType=SERVICE")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?entityId=" + seeded.entityPrefix() + "-2")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].entityType").value("SERVICE"));
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor="
                                        + seeded.actor()
                                        + "&entityType=BILLER&action=TEST_ONE")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void pagingAndSizeCapApply() throws Exception {
        Seeded seeded = seedFourRows();

        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor=" + seeded.actor() + "&page=1&size=2")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].reason").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.items[1].reason").value("first"));

        // size is clamped to paylink.audit.max-page-size (100), never rejected.
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor=" + seeded.actor() + "&size=500")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void fromAndToAreInclusiveWholeUtcDays() throws Exception {
        String actor = "tester-" + UUID.randomUUID().toString().substring(0, 8);
        write(
                actor,
                "TEST_DAY",
                "BILLER",
                "day-1",
                null,
                "day start",
                Instant.parse("2026-04-01T00:00:00Z"));
        write(
                actor,
                "TEST_DAY",
                "BILLER",
                "day-2",
                null,
                "day end",
                Instant.parse("2026-04-01T23:59:59Z"));
        write(
                actor,
                "TEST_DAY",
                "BILLER",
                "day-3",
                null,
                "next day",
                Instant.parse("2026-04-02T00:00:00Z"));

        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor="
                                        + actor
                                        + "&from=2026-04-01&to=2026-04-01")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor="
                                        + actor
                                        + "&from=2026-04-01&to=2026-04-02")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?actor=" + actor + "&to=2026-03-31")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void badDatesAndPagingAre400ValidationFailed() throws Exception {
        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?from=2026-04-02&to=2026-04-01")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors.length()").value(1));

        mockMvc.perform(
                        get("/api/v1/admin/audit-logs?from=2026-13-01")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(get("/api/v1/admin/audit-logs?page=-1").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/admin/audit-logs?size=0").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/admin/audit-logs?page=abc").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("page"));
    }

    @Test
    void onlyAdminCanReadTheAuditLog() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-logs").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/audit-logs").with(httpBasic("customer", "demo")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/admin/audit-logs").with(httpBasic("agent", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/audit-logs").with(httpBasic("support", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/audit-logs")).andExpect(status().isUnauthorized());
    }
}
