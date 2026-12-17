package com.paylink.payments;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.ObjectMapper;

/**
 * Verifies the real {@link com.paylink.payments.application.PaymentOrchestrator} satisfies {@link
 * PaymentServiceContract} on real PostgreSQL 18 and real provider modules (Issue #38).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PaymentOrchestratorContractTest extends PaymentServiceContract {

    private static final UUID TOPUPNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");
    private static final WireMockServer TOPUPNET_SERVER = startWireMock();

    private static WireMockServer startWireMock() {
        WireMockServer server =
                new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    @AfterAll
    static void stopWireMock() {
        TOPUPNET_SERVER.stop();
    }

    @DynamicPropertySource
    static void overrideBillerUrl(DynamicPropertyRegistry registry) {
        registry.add("paylink.integration.billers.topupnet.base-url", TOPUPNET_SERVER::baseUrl);
        registry.add("paylink.payments.retry-poll-interval", () -> "PT1H");
    }

    @Autowired private PaymentService paymentService;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void resetStubs() {
        TOPUPNET_SERVER.resetAll();
        circuitBreakerRegistry.circuitBreaker("topupnet").reset();
        TOPUPNET_SERVER.stubFor(
                post(urlEqualTo("/v1/topups/validate"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "eligible": true,
                                                  "amountDue": "100.00",
                                                  "subscriberName": "Contract Customer",
                                                  "billerReference": "TOP-VAL-CONTRACT"
                                                }
                                                """)));
        TOPUPNET_SERVER.stubFor(
                post(urlEqualTo("/v1/topups"))
                        .willReturn(
                                aResponse()
                                        .withStatus(202)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "status": "ACCEPTED",
                                                  "billerReference": "TOP-REQ-CONTRACT"
                                                }
                                                """)));
    }

    @Override
    protected PaymentService paymentService() {
        return paymentService;
    }

    @Override
    protected String seedSentToBillerPayment() {
        UUID customerId = registerAndFundCustomer();
        BillInquiryView inquiry =
                paymentService.inquire(
                        new InquiryCommand(
                                customerId,
                                TOPUPNET_SERVICE_ID,
                                Map.of("phone_number", "01012345678")));
        PaymentResult result =
                paymentService.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null),
                        "CONTRACT-" + UUID.randomUUID());
        return result.reference();
    }

    private UUID registerAndFundCustomer() {
        String phone = "010" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        String password = "Password123!";
        try {
            MvcResult reg =
                    mockMvc.perform(
                                    MockMvcRequestBuilders.post("/api/v1/customers")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    """
                                                    {
                                                      "fullName": "Contract Customer",
                                                      "phone": "%s",
                                                      "email": "contract-%s@paylink.local",
                                                      "password": "%s"
                                                    }
                                                    """
                                                            .formatted(
                                                                    phone,
                                                                    UUID.randomUUID(),
                                                                    password)))
                            .andExpect(status().isCreated())
                            .andReturn();
            UUID customerId =
                    UUID.fromString(
                            objectMapper
                                    .readTree(reg.getResponse().getContentAsString())
                                    .get("customerId")
                                    .asString());

            mockMvc.perform(
                            MockMvcRequestBuilders.post("/api/v1/wallets/me/top-ups")
                                    .with(httpBasic(phone, password))
                                    .header(
                                            "Idempotency-Key",
                                            "CONTRACT-TOPUP-" + UUID.randomUUID())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"amount\":\"1000.00\"}"))
                    .andExpect(status().isCreated());
            return customerId;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to register contract test customer", ex);
        }
    }
}
