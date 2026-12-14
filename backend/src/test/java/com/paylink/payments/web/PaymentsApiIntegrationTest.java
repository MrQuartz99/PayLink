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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end MockMvc + Testcontainers PostgreSQL + WireMock integration test for FR-8, FR-9, FR-10,
 * and FR-12 on real modules.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PaymentsApiIntegrationTest {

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

    @BeforeEach
    void resetStubs() {
        ELECTROCO_SERVER.resetAll();
    }

    @Test
    void fullInquiryPayIdempotencyAndHistoryFlowWorksOnPostgres() throws Exception {
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v1/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"billerReference":"ELC-INQ-99","customerName":"Omar Adel","amountDue":"350.00"}
                                                """)));
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v1/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"status":"CONFIRMED","billerReference":"ELC-TXN-99","message":"Paid"}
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

        ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v1/bills/pay")));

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
}
