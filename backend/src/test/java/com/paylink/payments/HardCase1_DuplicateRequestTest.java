package com.paylink.payments;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.WalletBalance;
import com.paylink.accounts.WalletService;
import com.paylink.payments.application.PaymentsProperties;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.shared.ConflictException;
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
 * Hard Case 1 (Brief section 2.7 / FR-10) on real PostgreSQL 18 and real provider modules:
 * duplicate payment requests with the same Idempotency-Key (both sequential and parallel) produce
 * exactly one payment, one wallet debit, one fee credit, one biller call, and one {@link
 * PaymentCompleted} event; reusing the key with a changed payload returns a 409 conflict.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class HardCase1_DuplicateRequestTest {

    private static final UUID ELECTROCO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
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
        registry.add("paylink.payments.retry-poll-interval", () -> "PT1H");
    }

    @Autowired private PaymentService paymentService;
    @Autowired private WalletService walletService;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentsProperties paymentsProperties;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;
    @Autowired private ApplicationEvents applicationEvents;

    @BeforeEach
    void resetBillerState() {
        ELECTROCO_SERVER.resetAll();
        circuitBreakerRegistry.circuitBreaker("electroco").reset();
    }

    @Test
    void duplicateRequestWithSameKeyProducesOnePaymentOneHoldAndSameResult() throws Exception {
        stubElectroCoConfirm("35000", 0);
        TestCustomer customer = registerAndFundCustomer("1000.00");
        Money feeBefore =
                walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available();

        BillInquiryView inquiry =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        String idempotencyKey = "HC1-SEQ-" + UUID.randomUUID();

        PaymentResult first =
                paymentService.pay(
                        new PayCommand(inquiry.inquiryId(), customer.customerId(), null),
                        idempotencyKey);
        PaymentResult duplicate =
                paymentService.pay(
                        new PayCommand(inquiry.inquiryId(), customer.customerId(), null),
                        idempotencyKey);

        assertThat(duplicate).isEqualTo(first);
        assertThat(first.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(paymentRepository.countByCustomerId(customer.customerId())).isEqualTo(1L);
        ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v2/bills/pay")));

        WalletBalance balance = walletService.balanceOf(customer.walletId());
        assertThat(balance.available()).isEqualTo(Money.of("647.50"));
        assertThat(balance.held()).isEqualTo(Money.zero());

        Money feeAfter =
                walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available();
        assertThat(feeAfter).isEqualTo(feeBefore.add(Money.of("2.50")));

        long completedEvents =
                applicationEvents.stream(PaymentCompleted.class)
                        .filter(e -> e.reference().equals(first.reference()))
                        .count();
        assertThat(completedEvents).isEqualTo(1L);
    }

    @Test
    void reusingIdempotencyKeyWithDifferentPayloadThrowsConflict409() throws Exception {
        stubElectroCoConfirm("35000", 0);
        TestCustomer customer = registerAndFundCustomer("1000.00");

        BillInquiryView inquiry1 =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        BillInquiryView inquiry2 =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        String idempotencyKey = "HC1-CONFLICT-" + UUID.randomUUID();

        paymentService.pay(
                new PayCommand(inquiry1.inquiryId(), customer.customerId(), null), idempotencyKey);

        assertThatThrownBy(
                        () ->
                                paymentService.pay(
                                        new PayCommand(
                                                inquiry2.inquiryId(), customer.customerId(), null),
                                        idempotencyKey))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "IDEMPOTENCY_KEY_CONFLICT");

        mockMvc.perform(
                        MockMvcRequestBuilders.post("/api/v1/payments")
                                .with(httpBasic(customer.phone(), customer.password()))
                                .header("Idempotency-Key", idempotencyKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + inquiry2.inquiryId() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v2/bills/pay")));
        assertThat(paymentRepository.countByCustomerId(customer.customerId())).isEqualTo(1L);
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOneHoldAndOneBillerCall() throws Exception {
        // Short biller latency ensures threads overlap across both the DB unique constraint
        // and the in-flight SENT_TO_BILLER window.
        stubElectroCoConfirm("35000", 80);
        TestCustomer customer = registerAndFundCustomer("1000.00");
        Money feeBefore =
                walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available();

        BillInquiryView inquiry =
                paymentService.inquire(
                        new InquiryCommand(
                                customer.customerId(),
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        String idempotencyKey = "HC1-PARALLEL-" + UUID.randomUUID();

        int threads = 8;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResult>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                Callable<PaymentResult> task =
                        () -> {
                            ready.countDown();
                            start.await();
                            return paymentService.pay(
                                    new PayCommand(
                                            inquiry.inquiryId(), customer.customerId(), null),
                                    idempotencyKey);
                        };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();

            List<PaymentResult> results = new ArrayList<>();
            for (Future<PaymentResult> future : futures) {
                results.add(future.get());
            }

            String expectedRef = results.getFirst().reference();
            assertThat(results)
                    .hasSize(threads)
                    .extracting(PaymentResult::reference)
                    .containsOnly(expectedRef);
            assertThat(results).extracting(PaymentResult::total).containsOnly(Money.of("352.50"));

            assertThat(paymentService.findByReference(expectedRef))
                    .get()
                    .extracting(PaymentView::status)
                    .isEqualTo(PaymentStatus.COMPLETED);
            assertThat(paymentRepository.countByCustomerId(customer.customerId())).isEqualTo(1L);
            ELECTROCO_SERVER.verify(1, postRequestedFor(urlEqualTo("/v2/bills/pay")));

            WalletBalance balance = walletService.balanceOf(customer.walletId());
            assertThat(balance.available()).isEqualTo(Money.of("647.50"));
            assertThat(balance.held()).isEqualTo(Money.zero());

            Money feeAfter =
                    walletService.balanceOf(paymentsProperties.feeIncomeWalletId()).available();
            assertThat(feeAfter).isEqualTo(feeBefore.add(Money.of("2.50")));

            long completedEvents =
                    applicationEvents.stream(PaymentCompleted.class)
                            .filter(e -> e.reference().equals(expectedRef))
                            .count();
            assertThat(completedEvents).isEqualTo(1L);
        }
    }

    private void stubElectroCoConfirm(String amountDue, int payDelayMs) {
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "biller_reference": "ELC-INQ-HC1",
                                                  "customer_name": "HC1 Customer",
                                                  "amount_due_piasters": "%s"
                                                }
                                                """
                                                        .formatted(amountDue))));
        ELECTROCO_SERVER.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withFixedDelay(payDelayMs)
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "status": "CONFIRMED",
                                                  "biller_reference": "ELC-TXN-HC1",
                                                  "message": "Paid"
                                                }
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
                                                  "fullName": "HC1 Integration Customer",
                                                  "phone": "%s",
                                                  "email": "hc1-%s@paylink.local",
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
                                .header("Idempotency-Key", "HC1-TOPUP-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":\"" + topUpAmount + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value(topUpAmount));
        return new TestCustomer(customerId, walletId, phone, password);
    }

    private record TestCustomer(UUID customerId, UUID walletId, String phone, String password) {}
}
