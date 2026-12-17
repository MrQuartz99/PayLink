package com.paylink.audit;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * NFR-5 end-to-end proof: drives real HTTP flows (register, admin verification, top-up, a bill
 * payment the biller confirms, a payment the biller refuses so the hold is released, and a biller
 * disable/enable cycle) and then asserts in SQL that every {@code accounts.ledger_entry} row has
 * exactly one {@code MONEY_*} audit row (same wallet, action, amount and reference, as a multiset)
 * and every admin action has exactly one audit row. Reading tables in a test is allowed; production
 * code must not.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuditCoverageIntegrationTest {

    private static final String ELECTROCO_ID = "11111111-0000-4000-8000-000000000001";
    private static final String ELECTRICITY_SERVICE_ID = "22222222-0000-4000-8000-000000000001";

    private static final WireMockServer ELECTROCO_SERVER = startWireMock();

    private static WireMockServer startWireMock() {
        WireMockServer server =
                new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    @AfterAll
    static void stopWireMock() {
        ELECTROCO_SERVER.stop();
    }

    @DynamicPropertySource
    static void overrideBillerUrl(DynamicPropertyRegistry registry) {
        registry.add("paylink.integration.billers.electroco.base-url", ELECTROCO_SERVER::baseUrl);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetStubs() {
        ELECTROCO_SERVER.resetAll();
    }

    private void stubInquiry() {
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(
                                urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-NFR5","customer_name":"Nfr Five","amount_due_piasters":"35000"}
                                                """)));
    }

    private String inquireAndPay(String phone, String password, String idempotencyKey)
            throws Exception {
        MvcResult inquiry =
                mockMvc.perform(
                                post("/api/v1/payments/inquiries")
                                        .with(httpBasic(phone, password))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"serviceId\":\""
                                                        + ELECTRICITY_SERVICE_ID
                                                        + "\",\"inputs\":{\"meter_number\":\"12345678901\"}}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String inquiryId =
                objectMapper
                        .readTree(inquiry.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();
        MvcResult pay =
                mockMvc.perform(
                                post("/api/v1/payments")
                                        .with(httpBasic(phone, password))
                                        .header("Idempotency-Key", idempotencyKey)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"inquiryId\":\"" + inquiryId + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        JsonNode payBody = objectMapper.readTree(pay.getResponse().getContentAsString());
        assertThat(payBody.get("status").asString()).isIn("COMPLETED", "REFUNDED");
        return payBody.get("reference").asString();
    }

    private long count(String sql, Object... args) {
        Long result = jdbcTemplate.queryForObject(sql, Long.class, args);
        return result != null ? result : 0;
    }

    private List<Map<String, Object>> auditRows(String action, String entityId) {
        return jdbcTemplate.queryForList(
                "SELECT actor, actor_role, action, entity_type, entity_id, amount, reason"
                        + " FROM audit.audit_log WHERE action = ? AND entity_id = ?"
                        + " ORDER BY occurred_at ASC",
                action,
                entityId);
    }

    @Test
    void everyLedgerRowAndAdminActionHasExactlyOneAuditRow() throws Exception {
        long billersDisabledBefore =
                count(
                        "SELECT COUNT(*) FROM audit.audit_log"
                                + " WHERE action = 'BILLER_DISABLED' AND entity_id = ?",
                        ELECTROCO_ID);
        long billersEnabledBefore =
                count(
                        "SELECT COUNT(*) FROM audit.audit_log"
                                + " WHERE action = 'BILLER_ENABLED' AND entity_id = ?",
                        ELECTROCO_ID);

        try {
            // 1. Register a customer and have an admin verify them (CUSTOMER_VERIFIED).
            String phone =
                    String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
            String password = "Password123!";
            MvcResult registered =
                    mockMvc.perform(
                                    post("/api/v1/customers")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    """
                                                    {"fullName":"Nfr Five","phone":"%s","email":"nfr5-%s@paylink.local","password":"%s"}
                                                    """
                                                            .formatted(
                                                                    phone,
                                                                    UUID.randomUUID(),
                                                                    password)))
                            .andExpect(status().isCreated())
                            .andReturn();
            JsonNode registeredBody =
                    objectMapper.readTree(registered.getResponse().getContentAsString());
            String customerId = registeredBody.get("customerId").asString();
            String walletId = registeredBody.get("walletId").asString();

            mockMvc.perform(
                            post("/api/v1/admin/customers/" + customerId + "/verification")
                                    .with(httpBasic("admin", "demo"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"reason\":\"KYC documents checked\"}"))
                    .andExpect(status().isOk());

            // 2. Top up (MONEY_TOP_UP).
            mockMvc.perform(
                            post("/api/v1/wallets/me/top-ups")
                                    .with(httpBasic(phone, password))
                                    .header("Idempotency-Key", "TOPUP-NFR5-" + UUID.randomUUID())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"amount\":\"1000.00\"}"))
                    .andExpect(status().isCreated());

            // 3. Pay a bill the biller confirms (MONEY_HOLD, MONEY_CAPTURE, MONEY_FEE_INCOME).
            stubInquiry();
            ELECTROCO_SERVER.stubFor(
                    com.github.tomakehurst.wiremock.client.WireMock.post(
                                    urlEqualTo("/v2/bills/pay"))
                            .willReturn(
                                    aResponse()
                                            .withStatus(200)
                                            .withHeader("Content-Type", "application/json")
                                            .withBody(
                                                    """
                                                    {"status":"CONFIRMED","biller_reference":"ELC-TXN-NFR5","message":"Paid"}
                                                    """)));
            String completedRef =
                    inquireAndPay(phone, password, "PAY-NFR5-OK-" + UUID.randomUUID());

            // 4. Pay a bill the biller refuses: hold released (MONEY_HOLD, MONEY_HOLD_RELEASE).
            ELECTROCO_SERVER.resetAll();
            stubInquiry();
            ELECTROCO_SERVER.stubFor(
                    com.github.tomakehurst.wiremock.client.WireMock.post(
                                    urlEqualTo("/v2/bills/pay"))
                            .willReturn(
                                    aResponse()
                                            .withStatus(400)
                                            .withHeader("Content-Type", "application/json")
                                            .withBody(
                                                    """
                                                    {"status":"REFUSED","error_code":"ELC_AMOUNT_MISMATCH","message":"Amount mismatch"}
                                                    """)));
            inquireAndPay(phone, password, "PAY-NFR5-FAIL-" + UUID.randomUUID());

            // The exact money rows written by these flows for this wallet.
            assertThat(auditRows("MONEY_TOP_UP", walletId)).hasSize(1);
            assertThat(auditRows("MONEY_HOLD", walletId)).hasSize(2);
            assertThat(auditRows("MONEY_CAPTURE", walletId)).hasSize(1);
            assertThat(auditRows("MONEY_HOLD_RELEASE", walletId)).hasSize(1);
            assertThat(
                            jdbcTemplate.queryForList(
                                    "SELECT COUNT(*) AS c FROM audit.audit_log"
                                            + " WHERE action = 'MONEY_FEE_INCOME' AND reason = ?",
                                    completedRef))
                    .extracting(row -> ((Number) row.get("c")).longValue())
                    .containsExactly(1L);

            // 5. Verification audit row: exactly one, fully filled in.
            List<Map<String, Object>> verified = auditRows("CUSTOMER_VERIFIED", customerId);
            assertThat(verified).hasSize(1);
            assertThat(verified.get(0).get("actor")).isEqualTo("admin");
            assertThat(verified.get(0).get("actor_role")).isEqualTo("ADMIN");
            assertThat(verified.get(0).get("entity_type")).isEqualTo("CUSTOMER");
            assertThat(verified.get(0).get("amount")).isNull();
            assertThat(verified.get(0).get("reason")).isEqualTo("KYC documents checked");

            // 6. Disable and re-enable ElectroCo (BILLER_DISABLED / BILLER_ENABLED).
            mockMvc.perform(
                            patch("/api/v1/admin/billers/" + ELECTROCO_ID)
                                    .with(httpBasic("admin", "demo"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"active\":false,\"reason\":\"Biller outage\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false));
            mockMvc.perform(
                            patch("/api/v1/admin/billers/" + ELECTROCO_ID)
                                    .with(httpBasic("admin", "demo"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"active\":true,\"reason\":\"Biller recovered\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(true));

            assertThat(
                            count(
                                    "SELECT COUNT(*) FROM audit.audit_log"
                                            + " WHERE action = 'BILLER_DISABLED' AND entity_id = ?",
                                    ELECTROCO_ID))
                    .isEqualTo(billersDisabledBefore + 1);
            assertThat(
                            count(
                                    "SELECT COUNT(*) FROM audit.audit_log"
                                            + " WHERE action = 'BILLER_ENABLED' AND entity_id = ?",
                                    ELECTROCO_ID))
                    .isEqualTo(billersEnabledBefore + 1);
            List<Map<String, Object>> disabledRows = auditRows("BILLER_DISABLED", ELECTROCO_ID);
            assertThat(disabledRows.get(disabledRows.size() - 1).get("actor")).isEqualTo("admin");
            assertThat(disabledRows.get(disabledRows.size() - 1).get("actor_role"))
                    .isEqualTo("ADMIN");
            assertThat(disabledRows.get(disabledRows.size() - 1).get("reason"))
                    .isEqualTo("Biller outage");
        } finally {
            // Never leave the seeded ElectroCo disabled for other tests sharing this database.
            Boolean active =
                    jdbcTemplate.queryForObject(
                            "SELECT active FROM catalog.biller WHERE id = ?",
                            Boolean.class,
                            UUID.fromString(ELECTROCO_ID));
            if (Boolean.FALSE.equals(active)) {
                mockMvc.perform(
                                patch("/api/v1/admin/billers/" + ELECTROCO_ID)
                                        .with(httpBasic("admin", "demo"))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"active\":true,\"reason\":\"restore after test\"}"))
                        .andReturn();
            }
        }

        // 7. The whole ledger and the money audit rows match as multisets.
        // accounts.ledger_entry has type + signed deltas + reference (no amount column), and
        // audit rows carry no ledger id, so group both sides by (wallet, MONEY_<type>, greatest
        // absolute delta / amount, reference / reason) with counts.
        List<String> ledgerSide =
                jdbcTemplate.query(
                        "SELECT wallet_id::text AS wallet, 'MONEY_' || type AS action,"
                                + " GREATEST(ABS(available_delta), ABS(held_delta)) AS amount,"
                                + " reference AS reason, COUNT(*) AS c"
                                + " FROM accounts.ledger_entry"
                                + " GROUP BY wallet_id, type,"
                                + " GREATEST(ABS(available_delta), ABS(held_delta)), reference",
                        (rows, rowNum) ->
                                rows.getString("wallet")
                                        + "|"
                                        + rows.getString("action")
                                        + "|"
                                        + rows.getBigDecimal("amount").toPlainString()
                                        + "|"
                                        + rows.getString("reason")
                                        + "|"
                                        + rows.getLong("c"));
        List<String> auditSide =
                jdbcTemplate.query(
                        "SELECT entity_id AS wallet, action, amount, reason, COUNT(*) AS c"
                                + " FROM audit.audit_log WHERE action LIKE 'MONEY_%'"
                                + " GROUP BY entity_id, action, amount, reason",
                        (rows, rowNum) ->
                                rows.getString("wallet")
                                        + "|"
                                        + rows.getString("action")
                                        + "|"
                                        + rows.getBigDecimal("amount").toPlainString()
                                        + "|"
                                        + rows.getString("reason")
                                        + "|"
                                        + rows.getLong("c"));

        assertThat(count("SELECT COUNT(*) FROM accounts.ledger_entry"))
                .isEqualTo(
                        count("SELECT COUNT(*) FROM audit.audit_log WHERE action LIKE 'MONEY_%'"));
        assertThat(auditSide).containsExactlyInAnyOrderElementsOf(ledgerSide);
    }
}
