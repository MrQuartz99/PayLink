package com.paylink.payments;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.WalletBalance;
import com.paylink.accounts.WalletService;
import com.paylink.payments.application.PaymentsProperties;
import com.paylink.payments.application.RetryTaskWorker;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentEvent;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.shared.Money;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Hard Case 3 (Brief section 2.7 / FR-12) on real PostgreSQL 18 and real provider modules: when
 * AquaCo refuses a payment over SOAP 1.1 (immediately, on retry after UNKNOWN, or under parallel
 * load), the payment transitions through FAILED to REFUNDED, the full held amount is released back
 * to the customer's available balance, no fee income is credited, the refusal reason is preserved,
 * and {@link PaymentFailed} + {@link PaymentRefunded} events are published.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class HardCase3_BillerRefusalTest {

    private static final UUID AQUACO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final WireMockServer AQUACO_SERVER = startWireMock();

    private static WireMockServer startWireMock() {
        WireMockServer server =
                new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    @AfterAll
    static void stopWireMock() {
        AQUACO_SERVER.stop();
    }

    @DynamicPropertySource
    static void overrideBillerUrl(DynamicPropertyRegistry registry) {
        registry.add("paylink.integration.billers.aquaco.base-url", AQUACO_SERVER::baseUrl);
        registry.add("paylink.payments.retry-delays", () -> "PT0S,PT5M,PT15M");
        registry.add("paylink.payments.retry-poll-interval", () -> "PT1H");
    }

    @Autowired private PaymentService paymentService;
    @Autowired private WalletService walletService;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentsProperties paymentsProperties;
    @Autowired private RetryTaskWorker retryTaskWorker;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;
    @Autowired private ApplicationEvents applicationEvents;

    @BeforeEach
    void resetBillerState() {
        AQUACO_SERVER.resetAll();
        circuitBreakerRegistry.circuitBreaker("aquaco").reset();
    }

    @Test
    void aquaCoRefusalTransitionsFailedThenRefundedReleasesHoldAndKeepsReason() throws Exception {
        stubAquaCoInquiry("200.00");
        stubAquaCoSoapFaultRefusal(0);

        TestCustomer customer = registerAndFundCustomer("1000.00");
        Money feeBefore =
                walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available();

        BillInquiryView inquiry =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                AQUACO_SERVICE_ID,
                                Map.of("account_number", "123456789")));

        PaymentResult result =
                paymentService.pay(
                        new PayCommand(inquiry.inquiryId(), customer.customerId(), null),
                        "HC3-REF-" + UUID.randomUUID());

        assertThat(result.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(result.reason()).contains("AMOUNT_EXCEEDS_BILL").contains("Amount exceeds bill");

        // Exact persisted lifecycle: INITIATED -> FUNDS_HELD -> SENT_TO_BILLER -> FAILED ->
        // REFUNDED
        Payment saved = paymentRepository.findByReference(result.reference()).orElseThrow();
        assertThat(saved.events())
                .extracting(PaymentEvent::toStatus)
                .containsExactly(
                        PaymentStatus.INITIATED,
                        PaymentStatus.FUNDS_HELD,
                        PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.FAILED,
                        PaymentStatus.REFUNDED);
        assertThat(saved.failureReason()).contains("AMOUNT_EXCEEDS_BILL");

        // Full hold released back to customer; fee wallet untouched; circuit breaker stays CLOSED.
        WalletBalance balance = walletService.balanceOf(customer.walletId());
        assertThat(balance.available()).isEqualTo(Money.of("1000.00"));
        assertThat(balance.held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available())
                .isEqualTo(feeBefore);
        assertThat(circuitBreakerRegistry.circuitBreaker("aquaco").getState().name())
                .isEqualTo("CLOSED");

        assertThat(
                        applicationEvents.stream(PaymentFailed.class)
                                .filter(e -> e.reference().equals(result.reference()))
                                .toList())
                .singleElement()
                .satisfies(e -> assertThat(e.reason()).contains("AMOUNT_EXCEEDS_BILL"));
        assertThat(
                        applicationEvents.stream(PaymentRefunded.class)
                                .filter(e -> e.reference().equals(result.reference()))
                                .count())
                .isEqualTo(1L);
    }

    @Test
    void lateRefusalOnUnknownRetryTransitionsUnknownFailedRefundedAndReleasesHold()
            throws Exception {
        stubAquaCoInquiry("200.00");
        // HTTP 504 maps immediately to NO_ANSWER -> UNKNOWN with hold kept.
        AQUACO_SERVER.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("PayBill"))
                        .willReturn(aResponse().withStatus(504)));
        // Status query confirms AquaCo refused the payment.
        AQUACO_SERVER.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("GetPaymentStatus"))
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
                                                    <tns:GetPaymentStatusResponse>
                                                      <tns:Status>REFUSED</tns:Status>
                                                      <tns:ErrorCode>AQU_AMOUNT_EXCEEDS_BILL</tns:ErrorCode>
                                                      <tns:Message>Amount exceeds bill</tns:Message>
                                                    </tns:GetPaymentStatusResponse>
                                                  </soapenv:Body>
                                                </soapenv:Envelope>
                                                """)));

        TestCustomer customer = registerAndFundCustomer("1000.00");
        BillInquiryView inquiry =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                AQUACO_SERVICE_ID,
                                Map.of("account_number", "123456789")));

        PaymentResult initial =
                paymentService.pay(
                        new PayCommand(inquiry.inquiryId(), customer.customerId(), null),
                        "HC3-LATE-" + UUID.randomUUID());
        assertThat(initial.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(walletService.balanceOf(customer.walletId()).available())
                .isEqualTo(Money.of("797.50"));
        assertThat(walletService.balanceOf(customer.walletId()).held())
                .isEqualTo(Money.of("202.50"));

        assertThat(retryTaskWorker.processDueTasks()).isGreaterThanOrEqualTo(1);

        Payment saved = paymentRepository.findByReference(initial.reference()).orElseThrow();
        assertThat(saved.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(saved.failureReason()).contains("AMOUNT_EXCEEDS_BILL");
        assertThat(saved.events())
                .extracting(PaymentEvent::toStatus)
                .containsExactly(
                        PaymentStatus.INITIATED,
                        PaymentStatus.FUNDS_HELD,
                        PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.UNKNOWN,
                        PaymentStatus.FAILED,
                        PaymentStatus.REFUNDED);

        WalletBalance balance = walletService.balanceOf(customer.walletId());
        assertThat(balance.available()).isEqualTo(Money.of("1000.00"));
        assertThat(balance.held()).isEqualTo(Money.zero());

        assertThat(
                        applicationEvents.stream(PaymentFailed.class)
                                .filter(e -> e.reference().equals(initial.reference()))
                                .count())
                .isEqualTo(1L);
        assertThat(
                        applicationEvents.stream(PaymentRefunded.class)
                                .filter(e -> e.reference().equals(initial.reference()))
                                .count())
                .isEqualTo(1L);
    }

    @Test
    void concurrentAquaCoRefusalsReleaseAllHoldsCleanlyOnPostgres() throws Exception {
        stubAquaCoInquiry("200.00");
        stubAquaCoSoapFaultRefusal(40);

        TestCustomer customer = registerAndFundCustomer("1000.00");
        int threads = 4;
        List<BillInquiryView> inquiries = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            inquiries.add(
                    paymentService.inquire(
                            new InquiryCommand(
                                    customer.customerId(),
                                    AQUACO_SERVICE_ID,
                                    Map.of("account_number", "123456789"))));
        }

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResult>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                UUID inquiryId = inquiries.get(i).inquiryId();
                Callable<PaymentResult> task =
                        () -> {
                            ready.countDown();
                            start.await();
                            return paymentService.pay(
                                    new PayCommand(inquiryId, customer.customerId(), null),
                                    "HC3-PAR-" + UUID.randomUUID());
                        };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();

            List<PaymentResult> results = new ArrayList<>();
            for (Future<PaymentResult> future : futures) {
                results.add(future.get());
            }

            assertThat(results)
                    .hasSize(threads)
                    .extracting(PaymentResult::status)
                    .containsOnly(PaymentStatus.REFUNDED);

            List<String> refs = results.stream().map(PaymentResult::reference).toList();
            assertThat(
                            applicationEvents.stream(PaymentFailed.class)
                                    .filter(e -> refs.contains(e.reference()))
                                    .count())
                    .isEqualTo(threads);
            assertThat(
                            applicationEvents.stream(PaymentRefunded.class)
                                    .filter(e -> refs.contains(e.reference()))
                                    .count())
                    .isEqualTo(threads);
        }

        WalletBalance balance = walletService.balanceOf(customer.walletId());
        assertThat(balance.available()).isEqualTo(Money.of("1000.00"));
        assertThat(balance.held()).isEqualTo(Money.zero());
    }

    private void stubAquaCoInquiry(String amountDue) {
        AQUACO_SERVER.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("InquireBill"))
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
                                                      <tns:BillerReference>AQU-INQ-HC3</tns:BillerReference>
                                                      <tns:SubscriberName>Nadia Khalil</tns:SubscriberName>
                                                      <tns:AmountDue>%s</tns:AmountDue>
                                                    </tns:InquireBillResponse>
                                                  </soapenv:Body>
                                                </soapenv:Envelope>
                                                """
                                                        .formatted(amountDue))));
    }

    private void stubAquaCoSoapFaultRefusal(int delayMs) {
        AQUACO_SERVER.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("PayBill"))
                        .willReturn(
                                aResponse()
                                        .withFixedDelay(delayMs)
                                        .withStatus(500)
                                        .withHeader("Content-Type", "text/xml; charset=utf-8")
                                        .withBody(
                                                """
                                                <soapenv:Envelope
                                                  xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                                  xmlns:tns="http://aquaco.eg/billing/v1">
                                                  <soapenv:Body>
                                                    <soapenv:Fault>
                                                      <faultcode>soapenv:Client</faultcode>
                                                      <faultstring>Amount too high</faultstring>
                                                      <detail>
                                                        <tns:AquaCoFault>
                                                          <tns:ErrorCode>AQU_AMOUNT_EXCEEDS_BILL</tns:ErrorCode>
                                                          <tns:Message>Amount exceeds bill</tns:Message>
                                                        </tns:AquaCoFault>
                                                      </detail>
                                                    </soapenv:Fault>
                                                  </soapenv:Body>
                                                </soapenv:Envelope>
                                                """)));
    }

    private TestCustomer registerAndFundCustomer(String topUpAmount) throws Exception {
        String phone = "010" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        String password = "Password123!";
        MvcResult reg =
                mockMvc.perform(
                                MockMvcRequestBuilders.post("/api/v1/customers")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "fullName": "HC3 Integration Customer",
                                                  "phone": "%s",
                                                  "email": "hc3-%s@paylink.local",
                                                  "password": "%s"
                                                }
                                                """
                                                        .formatted(
                                                                phone,
                                                                UUID.randomUUID(),
                                                                password)))
                        .andExpect(status().isCreated())
                        .andReturn();
        JsonNode json = objectMapper.readTree(reg.getResponse().getContentAsString());
        UUID customerId = UUID.fromString(json.get("customerId").asString());
        UUID walletId = UUID.fromString(json.get("walletId").asString());

        mockMvc.perform(
                        MockMvcRequestBuilders.post("/api/v1/wallets/me/top-ups")
                                .with(httpBasic(phone, password))
                                .header("Idempotency-Key", "HC3-TOPUP-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":\"" + topUpAmount + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value(topUpAmount));
        return new TestCustomer(customerId, walletId, phone, password);
    }

    private record TestCustomer(UUID customerId, UUID walletId, String phone, String password) {}
}
