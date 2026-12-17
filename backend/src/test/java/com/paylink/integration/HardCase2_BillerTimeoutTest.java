package com.paylink.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import com.paylink.payments.application.RetryTaskWorker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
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

/** End-to-end HC2 and cross-biller isolation checks using real adapters and PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class HardCase2_BillerTimeoutTest {

    private static final String ELECTROCO_SERVICE_ID = "22222222-0000-4000-8000-000000000001";
    private static final String AQUACO_ACCOUNT = "123456789";
    private static final WireMockServer ELECTROCO_SERVER = startWireMock();
    private static final WireMockServer AQUACO_SERVER = startWireMock();

    private static WireMockServer startWireMock() {
        WireMockServer server =
                new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    @AfterAll
    static void stopWireMock() {
        ELECTROCO_SERVER.stop();
        AQUACO_SERVER.stop();
    }

    @DynamicPropertySource
    static void overrideBillerEndpoints(DynamicPropertyRegistry registry) {
        registry.add("paylink.integration.billers.electroco.base-url", ELECTROCO_SERVER::baseUrl);
        registry.add("paylink.integration.billers.aquaco.base-url", AQUACO_SERVER::baseUrl);
        // Make the first persisted retry immediately due; production retry delays stay unchanged.
        registry.add("paylink.payments.retry-delays", () -> "PT0S,PT5M,PT15M");
        // The test invokes the worker directly to avoid timing races with the scheduled poller.
        registry.add("paylink.payments.retry-poll-interval", () -> "PT1H");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RetryTaskWorker retryTaskWorker;
    @Autowired private BillerGatewayFactory gatewayFactory;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void resetBillerState() {
        ELECTROCO_SERVER.resetAll();
        AQUACO_SERVER.resetAll();
        circuitBreakerRegistry.circuitBreaker("electroco").reset();
        circuitBreakerRegistry.circuitBreaker("aquaco").reset();
    }

    @Test
    void hardCase2TimeoutKeepsFundsHeldAndRetryCompletesPayment() throws Exception {
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(
                                urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "biller_reference": "ELC-INQ-HC2",
                                                  "customer_name": "HC2 Customer",
                                                  "amount_due_piasters": "35000"
                                                }
                                                """)));
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withFixedDelay(12_000)
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "status": "CONFIRMED",
                                                  "biller_reference": "ELC-TXN-HC2",
                                                  "message": "Payment confirmed after timeout"
                                                }
                                                """)));
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.get(
                                com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching(
                                        "/v2/bills/payments/.*"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "status": "CONFIRMED",
                                                  "biller_reference": "ELC-TXN-HC2",
                                                  "message": "Payment confirmed by status query"
                                                }
                                                """)));

        Customer customer = registerAndFundWallet();
        MvcResult inquiryResult =
                mockMvc.perform(
                                post("/api/v1/payments/inquiries")
                                        .with(httpBasic(customer.phone(), customer.password()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "serviceId": "%s",
                                                  "inputs": { "meter_number": "12345678901" }
                                                }
                                                """
                                                        .formatted(ELECTROCO_SERVICE_ID)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.total").value("352.50"))
                        .andReturn();
        String inquiryId =
                objectMapper
                        .readTree(inquiryResult.getResponse().getContentAsString())
                        .get("inquiryId")
                        .asString();

        Instant startedAt = Instant.now();
        MvcResult paymentResult =
                mockMvc.perform(
                                post("/api/v1/payments")
                                        .with(httpBasic(customer.phone(), customer.password()))
                                        .header("Idempotency-Key", "HC2-" + UUID.randomUUID())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"inquiryId\":\"" + inquiryId + "\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("UNKNOWN"))
                        .andReturn();
        Duration elapsed = Duration.between(startedAt, Instant.now());
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofSeconds(9));
        assertThat(elapsed).isLessThan(Duration.ofSeconds(12));

        JsonNode paymentJson =
                objectMapper.readTree(paymentResult.getResponse().getContentAsString());
        String paymentReference = paymentJson.get("reference").asString();

        // HC2: the customer has not been refunded while the biller outcome is still unknown.
        assertWallet(customer, "647.50", "352.50");

        // The first retry is due immediately only in this test. It calls the real adapter's
        // queryStatus endpoint and settles the same payment after the delayed pay response.
        assertThat(retryTaskWorker.processDueTasks()).isEqualTo(1);

        mockMvc.perform(
                        get("/api/v1/payments/" + paymentReference)
                                .with(httpBasic(customer.phone(), customer.password())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.status").value("COMPLETED"));
        assertWallet(customer, "647.50", "0.00");

        ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v2/bills/pay")));
        ELECTROCO_SERVER.verify(
                1,
                getRequestedFor(
                        com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching(
                                "/v2/bills/payments/.*")));
    }

    @Test
    void electroCoOutageDoesNotOpenAquaCoCircuitBreakerOrBlockItsAdapter() {
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(
                                urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(503)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "error_code": "ELC_UNAVAILABLE",
                                                  "message": "ElectroCo offline"
                                                }
                                                """)));
        AQUACO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo("/soap"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "text/xml; charset=utf-8")
                                        .withBody(
                                                """
                                                <soapenv:Envelope
                                                  xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                                  xmlns:tns="http://aquaco.eg/billing/v1">
                                                  <soapenv:Body>
                                                    <tns:InquireBillResponse>
                                                      <tns:BillerReference>
                                                        AQU-INQ-ISOLATION
                                                      </tns:BillerReference>
                                                      <tns:SubscriberName>
                                                        Isolation Customer
                                                      </tns:SubscriberName>
                                                      <tns:AmountDue>75.00</tns:AmountDue>
                                                    </tns:InquireBillResponse>
                                                  </soapenv:Body>
                                                </soapenv:Envelope>
                                                """)));

        BillerGateway electroCo = gatewayFactory.forBiller("ELECTROCO");
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(
                            () ->
                                    electroCo.inquire(
                                            new BillInquiryRequest(
                                                    "INQ-HC2-OUTAGE-" + UUID.randomUUID(),
                                                    "ELECTRICITY_BILL",
                                                    Map.of("meter_number", "12345678901"))))
                    .isInstanceOf(BillerUnavailableException.class);
        }

        assertThat(circuitBreakerRegistry.circuitBreaker("electroco").getState().name())
                .isEqualTo("OPEN");
        assertThat(circuitBreakerRegistry.circuitBreaker("aquaco").getState().name())
                .isEqualTo("CLOSED");

        BillInquiryResponse aquaCoInquiry =
                gatewayFactory
                        .forBiller("AQUACO")
                        .inquire(
                                new BillInquiryRequest(
                                        "INQ-AQUA-ISOLATION",
                                        "WATER_BILL",
                                        Map.of("account_number", AQUACO_ACCOUNT)));

        assertThat(aquaCoInquiry.amountDue().toJson()).isEqualTo("75.00");
        assertThat(aquaCoInquiry.billerReference()).isEqualTo("AQU-INQ-ISOLATION");
        assertThat(circuitBreakerRegistry.circuitBreaker("aquaco").getState().name())
                .isEqualTo("CLOSED");

        ELECTROCO_SERVER.verify(5, postRequestedFor(urlEqualTo("/v2/bills/inquire")));
        AQUACO_SERVER.verify(1, postRequestedFor(urlEqualTo("/soap")));
    }

    private Customer registerAndFundWallet() throws Exception {
        String phone =
                "010"
                        + java.util.concurrent.ThreadLocalRandom.current()
                                .nextInt(10_000_000, 100_000_000);
        String password = "Password123!";
        mockMvc.perform(
                        post("/api/v1/customers")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "fullName": "HC2 Integration Customer",
                                          "phone": "%s",
                                          "email": "hc2-%s@paylink.local",
                                          "password": "%s"
                                        }
                                        """
                                                .formatted(
                                                        phone,
                                                        UUID.randomUUID().toString(),
                                                        password)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/wallets/me/top-ups")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "HC2-TOPUP-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":\"1000.00\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value("1000.00"));
        return new Customer(phone, password);
    }

    private void assertWallet(Customer customer, String available, String held) throws Exception {
        mockMvc.perform(
                        get("/api/v1/wallets/me")
                                .with(httpBasic(customer.phone(), customer.password())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(available))
                .andExpect(jsonPath("$.held").value(held));
    }

    private record Customer(String phone, String password) {}
}
