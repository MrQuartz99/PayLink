package com.paylink.reconciliation.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.audit.AdminActionPerformed;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end MockMvc + Testcontainers PostgreSQL integration test for {@link
 * SupportReconciliationController}, {@code JpaReconciliationReportRepositoryAdapter}, and {@code
 * V68__create_reconciliation_schema_and_tables.sql} (FR-26, Hard Case 7).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class SupportReconciliationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ApplicationEvents applicationEvents;

    @Test
    void importListFilterByNullableParamsAndGetReportOnPostgres() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String electrocoFile = "electroco-2026-12-08-" + suffix + ".csv";
        String aquacoFile = "aquaco-2026-12-09-" + suffix + ".csv";

        String electrocoCsv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-PG-MISSING-"
                        + suffix
                        + ",ELC-100,12345,150.00,EGP,SETTLED,2026-12-08T10:15:00Z\n";

        String aquacoCsv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-PG-AQ-"
                        + suffix
                        + ",AQC-200,67890,90.00,EGP,SETTLED,2026-12-09T11:00:00Z\n";

        MvcResult importResult =
                mockMvc.perform(
                                multipart("/api/v1/support/reconciliation/import")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        electrocoFile,
                                                        "text/csv",
                                                        electrocoCsv.getBytes(
                                                                StandardCharsets.UTF_8)))
                                        .param("billerCode", "electroco")
                                        .param("businessDate", "2026-12-08")
                                        .with(httpBasic("support", "demo")))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
                        .andExpect(jsonPath("$.businessDate").value("2026-12-08"))
                        .andExpect(jsonPath("$.fileName").value(electrocoFile))
                        .andExpect(jsonPath("$.status").value("DISCREPANCIES_FOUND"))
                        .andExpect(jsonPath("$.mismatchCount").value(1))
                        .andExpect(
                                jsonPath("$.differences[0].differenceType")
                                        .value("MISSING_IN_PAYLINK"))
                        .andReturn();

        JsonNode created = objectMapper.readTree(importResult.getResponse().getContentAsString());
        String reportId = created.get("id").asText();

        assertThat(applicationEvents.stream(AdminActionPerformed.class))
                .anyMatch(
                        e ->
                                "RECONCILIATION_IMPORTED".equals(e.action())
                                        && reportId.equals(e.entityId()));

        // Re-uploading the same (billerCode, businessDate, fileName) returns 409 Conflict.
        mockMvc.perform(
                        multipart("/api/v1/support/reconciliation/import")
                                .file(
                                        new MockMultipartFile(
                                                "file",
                                                electrocoFile,
                                                "text/csv",
                                                electrocoCsv.getBytes(StandardCharsets.UTF_8)))
                                .param("billerCode", "ELECTROCO")
                                .param("businessDate", "2026-12-08")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isConflict());

        // Import a second report for AQUACO on a different date so all filter combinations are
        // exercised against Postgres.
        mockMvc.perform(
                        multipart("/api/v1/support/reconciliation/import")
                                .file(
                                        new MockMultipartFile(
                                                "file",
                                                aquacoFile,
                                                "text/csv",
                                                aquacoCsv.getBytes(StandardCharsets.UTF_8)))
                                .param("billerCode", "AQUACO")
                                .param("businessDate", "2026-12-09")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk());

        // 1. Both filters null (exercises Postgres JDBC null parameter handling).
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fileName", Matchers.hasItems(electrocoFile, aquacoFile)));

        // 2. businessDate only.
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports")
                                .param("businessDate", "2026-12-08")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fileName", Matchers.hasItem(electrocoFile)))
                .andExpect(jsonPath("$[*].fileName", Matchers.not(Matchers.hasItem(aquacoFile))));

        // 3. billerCode only (lowercase should match uppercased stored value).
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports")
                                .param("billerCode", "electroco")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fileName", Matchers.hasItem(electrocoFile)))
                .andExpect(jsonPath("$[*].fileName", Matchers.not(Matchers.hasItem(aquacoFile))));

        // 4. Both businessDate and lowercase billerCode.
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports")
                                .param("businessDate", "2026-12-09")
                                .param("billerCode", "aquaco")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fileName", Matchers.hasItem(aquacoFile)))
                .andExpect(
                        jsonPath("$[*].fileName", Matchers.not(Matchers.hasItem(electrocoFile))));

        // Get by ID returns report with differences loaded.
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports/" + reportId)
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reportId))
                .andExpect(jsonPath("$.differences", Matchers.hasSize(1)));

        // Missing report returns 404.
        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports/" + UUID.randomUUID())
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isNotFound());
    }

    @Test
    void emptyCsvReturnsBadRequestAndWrongRoleIsRejected() throws Exception {
        mockMvc.perform(
                        multipart("/api/v1/support/reconciliation/import")
                                .file(
                                        new MockMultipartFile(
                                                "file", "empty.csv", "text/csv", new byte[0]))
                                .param("billerCode", "ELECTROCO")
                                .param("businessDate", "2026-12-08")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        get("/api/v1/support/reconciliation/reports")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/support/reconciliation/reports"))
                .andExpect(status().isUnauthorized());
    }
}
