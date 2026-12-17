package com.paylink.payments.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletService;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.shared.Money;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end MockMvc + Testcontainers PostgreSQL + WireMock integration test for FR-8, FR-9, FR-10,
 * FR-12, FR-17, FR-20, FR-27, and FR-29 on real modules.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class PaymentsApiIntegrationTest {

    private static final UUID DEMO_AGENT_ID =
            UUID.fromString("33333333-0000-4000-8000-000000000002");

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
    @Autowired private WalletService walletService;
    @Autowired private ApplicationEvents applicationEvents;

    @BeforeEach
    void resetStubs() {
        ELECTROCO_SERVER.resetAll();
    }

    @Test
    void fullInquiryPayIdempotencyAndHistoryFlowWorksOnPostgres() throws Exception {
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-99","customer_name":"Omar Adel","amount_due_piasters":"35000"}
                                                """)));
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"status":"CONFIRMED","biller_reference":"ELC-TXN-99","message":"Paid"}
                                                """)));

        String phone = "01099887766";
        String password = "Password123!";

        // 1. Register a fresh customer
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/customers")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "fullName": "Omar Adel",
                                          "phone": "%s",
                                          "email": "omar.payments.it@paylink.local",
                                          "password": "%s"
                                        }
                                        """
                                                .formatted(phone, password)))
                .andExpect(status().isCreated());

        // 2. Top up wallet with 1000.00 EGP
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/wallets/me/top-ups")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "TOPUP-IT-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":\"1000.00\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value("1000.00"));

        // 3. Inquire ElectroCo bill (350.00 + 2.50 = 352.50)
        MvcResult inq1Result =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/payments/inquiries")
                                        .with(httpBasic(phone, password))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "serviceId": "22222222-0000-4000-8000-000000000001",
                                                  "inputs": { "meter_number": "12345678901" }
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.billAmount").value("350.00"))
                        .andExpect(jsonPath("$.fee").value("2.50"))
                        .andExpect(jsonPath("$.total").value("352.50"))
                        .andReturn();
        String inquiryId1 =
                objectMapper
                        .readTree(inq1Result.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();

        // 4. Pay with Idempotency-Key
        MvcResult payResult =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/payments")
                                        .with(httpBasic(phone, password))
                                        .header("Idempotency-Key", "PAY-IT-KEY-1")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"inquiryId\":\"" + inquiryId1 + "\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.total").value("352.50"))
                        .andReturn();
        JsonNode payJson = objectMapper.readTree(payResult.getResponse().getContentAsString());
        String paymentRef = payJson.get("reference").asString();

        // 5. Replay same Idempotency-Key -> same reference, no second biller call
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/payments")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "PAY-IT-KEY-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + inquiryId1 + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(paymentRef))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v2/bills/pay")));

        // 6. Reuse same Idempotency-Key with a second inquiry -> 409 Conflict
        MvcResult inq2Result =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/payments/inquiries")
                                        .with(httpBasic(phone, password))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "serviceId": "22222222-0000-4000-8000-000000000001",
                                                  "inputs": { "meter_number": "12345678901" }
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andReturn();
        String inquiryId2 =
                objectMapper
                        .readTree(inq2Result.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();
        assertThat(inquiryId2).isNotEqualTo(inquiryId1);

        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/payments")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "PAY-IT-KEY-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + inquiryId2 + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        // 7. Verify wallet balance is 647.50 available, 0.00 held
        mockMvc.perform(get("/api/v1/wallets/me").with(httpBasic(phone, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value("647.50"))
                .andExpect(jsonPath("$.held").value("0.00"));

        // 8. Verify payment list and detail timeline (4 state transitions)
        mockMvc.perform(get("/api/v1/payments").with(httpBasic(phone, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].reference").value(paymentRef));

        mockMvc.perform(get("/api/v1/payments/" + paymentRef).with(httpBasic(phone, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.reference").value(paymentRef))
                .andExpect(jsonPath("$.events.length()").value(4))
                .andExpect(jsonPath("$.events[0].status").value("INITIATED"))
                .andExpect(jsonPath("$.events[1].status").value("FUNDS_HELD"))
                .andExpect(jsonPath("$.events[2].status").value("SENT_TO_BILLER"))
                .andExpect(jsonPath("$.events[3].status").value("COMPLETED"));
    }

    @Test
    void agentCommissionSupportRefundApprovalAndAdminDashboardWorkOnRealModules() throws Exception {
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-AGT","customer_name":"Mona Adel","amount_due_piasters":"35000"}
                                                """)));
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"status":"CONFIRMED","biller_reference":"ELC-TXN-AGT","message":"Paid"}
                                                """)));

        String phone = "010" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        String password = "Password123!";
        MvcResult reg =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/customers")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "fullName": "Mona Adel",
                                                  "phone": "%s",
                                                  "email": "mona-%s@paylink.local",
                                                  "password": "%s"
                                                }
                                                """
                                                        .formatted(
                                                                phone,
                                                                UUID.randomUUID(),
                                                                password)))
                        .andExpect(status().isCreated())
                        .andReturn();
        String customerId =
                objectMapper
                        .readTree(reg.getResponse().getContentAsString())
                        .get("customerId")
                        .asString();

        UUID agentWalletId = walletService.walletIdOf(DEMO_AGENT_ID);
        // Demo agent starts with 0.00 opening balance; fund agent wallet before paying.
        walletService.credit(
                agentWalletId,
                Money.of("1000.00"),
                LedgerEntryType.TOP_UP,
                "AGT-IT-FUND-" + UUID.randomUUID());
        Money agentBefore = walletService.balanceOf(agentWalletId).available();

        // 1. Agent inquires and pays on behalf of the customer (350.00 + 2.50 = 352.50; 40%
        // commission = 1.00)
        MvcResult inqResult =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/agent/payments/inquiries")
                                        .with(httpBasic("agent", "demo"))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "customerId": "%s",
                                                  "serviceId": "22222222-0000-4000-8000-000000000001",
                                                  "inputs": { "meter_number": "12345678901" }
                                                }
                                                """
                                                        .formatted(customerId)))
                        .andExpect(status().isOk())
                        .andReturn();
        String inquiryId =
                objectMapper
                        .readTree(inqResult.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();

        MvcResult payResult =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/agent/payments")
                                        .with(httpBasic("agent", "demo"))
                                        .header("Idempotency-Key", "AGT-IT-" + UUID.randomUUID())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "customerId": "%s",
                                                  "inquiryId": "%s"
                                                }
                                                """
                                                        .formatted(customerId, inquiryId)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.commissionEarned").value("1.00"))
                        .andReturn();
        String paymentRef =
                objectMapper
                        .readTree(payResult.getResponse().getContentAsString())
                        .get("reference")
                        .asString();

        Money agentAfterPay = walletService.balanceOf(agentWalletId).available();
        assertThat(agentAfterPay)
                .isEqualTo(agentBefore.subtract(Money.of("352.50")).add(Money.of("1.00")));

        // 2. Customer submits refund request; Support approves twice -> credited once, payment
        // stays COMPLETED
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/payments/" + paymentRef + "/refunds")
                                .with(httpBasic(phone, password))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Wrong meter entered at terminal\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        MvcResult firstApprove =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post(
                                                "/api/v1/support/payments/"
                                                        + paymentRef
                                                        + "/refunds/approve")
                                        .with(httpBasic("support", "demo"))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"reason\":\"Verified with biller\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("APPROVED"))
                        .andReturn();
        String refundRequestId =
                objectMapper
                        .readTree(firstApprove.getResponse().getContentAsString())
                        .get("id")
                        .asString();

        // Second approval is idempotent and does not double-credit or double-audit.
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/support/payments/"
                                                + paymentRef
                                                + "/refunds/approve")
                                .with(httpBasic("support", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Retry click\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        Money agentAfterRefund = walletService.balanceOf(agentWalletId).available();
        assertThat(agentAfterRefund).isEqualTo(agentAfterPay.add(Money.of("352.50")));

        long auditEvents =
                applicationEvents.stream(AdminActionPerformed.class)
                        .filter(
                                e ->
                                        "REFUND_APPROVED".equals(e.action())
                                                && refundRequestId.equals(e.entityId()))
                        .count();
        assertThat(auditEvents).isEqualTo(1L);

        // 3. Support search (unfiltered & filtered) & detail show COMPLETED + APPROVED refund;
        // Admin dashboard returns real totals
        mockMvc.perform(get("/api/v1/support/payments").with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(
                        get("/api/v1/support/payments")
                                .param("reference", paymentRef)
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reference").value(paymentRef))
                .andExpect(jsonPath("$.items[0].status").value("COMPLETED"));

        mockMvc.perform(
                        get("/api/v1/support/payments/" + paymentRef)
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.status").value("COMPLETED"))
                .andExpect(jsonPath("$.refundRequest.status").value("APPROVED"));

        mockMvc.perform(get("/api/v1/admin/dashboard").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsToday").isNumber())
                .andExpect(jsonPath("$.feesEarned").isString())
                .andExpect(jsonPath("$.commissionsPaid").isString());
    }

    @Test
    void insufficientFundsPaymentPersistsRejectedWithoutRollbackError() throws Exception {
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-LOW","customer_name":"Low Balance","amount_due_piasters":"35000"}
                                                """)));

        String phone = "010" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        String password = "Password123!";
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/customers")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "fullName": "Low Balance Customer",
                                          "phone": "%s",
                                          "email": "low-%s@paylink.local",
                                          "password": "%s"
                                        }
                                        """
                                                .formatted(phone, UUID.randomUUID(), password)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/wallets/me/top-ups")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "LOW-TOPUP-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":\"10.00\"}"))
                .andExpect(status().isCreated());

        MvcResult inqResult =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/payments/inquiries")
                                        .with(httpBasic(phone, password))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "serviceId": "22222222-0000-4000-8000-000000000001",
                                                  "inputs": { "meter_number": "12345678901" }
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andReturn();
        String inquiryId =
                objectMapper
                        .readTree(inqResult.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();

        String idemKey = "LOW-PAY-" + UUID.randomUUID();
        MvcResult payResult =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/payments")
                                        .with(httpBasic(phone, password))
                                        .header("Idempotency-Key", idemKey)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"inquiryId\":\"" + inquiryId + "\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("REJECTED"))
                        .andReturn();
        String rejectedRef =
                objectMapper
                        .readTree(payResult.getResponse().getContentAsString())
                        .get("reference")
                        .asString();

        // Replay with the same Idempotency-Key returns the same REJECTED payment cleanly.
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/payments")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", idemKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + inquiryId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(rejectedRef))
                .andExpect(jsonPath("$.status").value("REJECTED"));

        ELECTROCO_SERVER.verify(0, postRequestedFor(urlEqualTo("/v2/bills/pay")));
        mockMvc.perform(get("/api/v1/wallets/me").with(httpBasic(phone, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value("10.00"))
                .andExpect(jsonPath("$.held").value("0.00"));
    }
}
