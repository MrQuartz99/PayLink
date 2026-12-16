package com.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.FakeWalletService;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.VerificationLevel;
import com.paylink.catalog.FakeCatalogService;
import com.paylink.fees.FakeFeeService;
import com.paylink.fraud.FakeFraudCheckService;
import com.paylink.integration.FakeBillerGatewayFactory;
import com.paylink.payments.application.PaymentOrchestrator;
import com.paylink.payments.application.PaymentsProperties;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Hard Case 1 (Brief section 2.7 / FR-10): Duplicate payment request with the same Idempotency-Key
 * produces exactly one payment, one wallet hold, and one biller call; reusing the key with a
 * changed request body returns a 409 conflict.
 */
class HardCase1_DuplicateRequestTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID ELECTROCO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");

    private FakeWalletService walletService;
    private FakeBillerGatewayFactory gatewayFactory;
    private Map<UUID, Payment> paymentsById;
    private UUID customerId;
    private UUID customerWalletId;
    private PaymentOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        FakeCatalogService catalogService = new FakeCatalogService();
        FakeCustomerService customerService = new FakeCustomerService();
        walletService = new FakeWalletService();
        FakeFeeService feeService = new FakeFeeService();
        FakeFraudCheckService fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();
        paymentsById = new ConcurrentHashMap<>();

        customerId = UUID.randomUUID();
        customerWalletId = walletService.openWallet(customerId, Money.of("1000.00"));
        UUID feeWalletId = walletService.openWallet(UUID.randomUUID(), Money.zero());
        customerService.add(
                new CustomerProfile(
                        customerId,
                        "Nadia Hassan",
                        "01012345678",
                        VerificationLevel.BASIC,
                        null,
                        customerWalletId));

        PaymentsProperties properties =
                new PaymentsProperties(
                        Duration.ofMinutes(15),
                        List.of(
                                Duration.ofMinutes(1),
                                Duration.ofMinutes(5),
                                Duration.ofMinutes(15)),
                        feeWalletId,
                        100);

        Map<UUID, BillInquiry> inquiries = new ConcurrentHashMap<>();
        Map<String, Payment> paymentsByRef = new ConcurrentHashMap<>();
        Map<String, IdempotencyRecord> idempotencies = new ConcurrentHashMap<>();
        Map<UUID, RetryTask> retryTasks = new ConcurrentHashMap<>();

        BillInquiryRepository inquiryRepo =
                new BillInquiryRepository() {
                    @Override
                    public void save(BillInquiry inquiry) {
                        inquiries.put(inquiry.id(), inquiry);
                    }

                    @Override
                    public Optional<BillInquiry> findById(UUID id) {
                        return Optional.ofNullable(inquiries.get(id));
                    }
                };

        PaymentRepository paymentRepo =
                new PaymentRepository() {
                    @Override
                    public void save(Payment payment) {
                        paymentsById.put(payment.id(), payment);
                        paymentsByRef.put(payment.reference(), payment);
                        payment.clearUncommittedEvents();
                    }

                    @Override
                    public Optional<Payment> findById(UUID id) {
                        return Optional.ofNullable(paymentsById.get(id));
                    }

                    @Override
                    public Optional<Payment> findByReference(String reference) {
                        return Optional.ofNullable(paymentsByRef.get(reference));
                    }

                    @Override
                    public Money sumPaidOrInFlightSince(UUID cid, Instant since) {
                        return Money.zero();
                    }

                    @Override
                    public int countRecentPaymentsSince(UUID cid, Instant since) {
                        return 0;
                    }

                    @Override
                    public List<Payment> findByCustomerId(UUID cid, int page, int size) {
                        return List.of();
                    }

                    @Override
                    public long countByCustomerId(UUID cid) {
                        return 0;
                    }
                };

        // Mirrors the PostgreSQL unique index uq_idempotency_record_key under concurrency.
        IdempotencyRepository idempotencyRepo =
                new IdempotencyRepository() {
                    @Override
                    public Optional<IdempotencyRecord> findByKey(String key) {
                        return Optional.ofNullable(idempotencies.get(key));
                    }

                    @Override
                    public void save(IdempotencyRecord record) {
                        IdempotencyRecord existing =
                                idempotencies.putIfAbsent(record.idempotencyKey(), record);
                        if (existing != null) {
                            throw new DataIntegrityViolationException(
                                    "Duplicate idempotency key: " + record.idempotencyKey());
                        }
                    }
                };

        RetryTaskRepository retryRepo =
                new RetryTaskRepository() {
                    @Override
                    public void save(RetryTask task) {
                        retryTasks.put(task.id(), task);
                    }

                    @Override
                    public List<RetryTask> findDuePending(Instant now) {
                        return List.of();
                    }

                    @Override
                    public List<RetryTask> findByPaymentId(UUID paymentId) {
                        return List.of();
                    }

                    @Override
                    public void cancelPendingForPayment(UUID paymentId, Instant now) {}
                };

        orchestrator =
                new PaymentOrchestrator(
                        catalogService,
                        customerService,
                        walletService,
                        feeService,
                        fraudCheckService,
                        gatewayFactory,
                        inquiryRepo,
                        paymentRepo,
                        idempotencyRepo,
                        retryRepo,
                        properties,
                        event -> {},
                        TransactionOperations.withoutTransaction(),
                        Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void duplicateRequestWithSameKeyProducesOnePaymentOneHoldAndSameResult() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult first =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "HC1-KEY");
        PaymentResult duplicate =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "HC1-KEY");

        assertThat(duplicate).isEqualTo(first);
        assertThat(first.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(paymentsById).hasSize(1);
        assertThat(gatewayFactory.gateway("ELECTROCO").paymentRequests()).hasSize(1);

        long holdCount =
                walletService.moneyMoved().stream()
                        .filter(e -> LedgerEntryType.HOLD.name().equals(e.entryType()))
                        .count();
        assertThat(holdCount).isEqualTo(1);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
    }

    @Test
    void reusingIdempotencyKeyWithDifferentPayloadThrowsConflict409() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry1 =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        BillInquiryView inquiry2 =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        orchestrator.pay(new PayCommand(inquiry1.inquiryId(), customerId, null), "HC1-CONFLICT");

        assertThatThrownBy(
                        () ->
                                orchestrator.pay(
                                        new PayCommand(inquiry2.inquiryId(), customerId, null),
                                        "HC1-CONFLICT"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "IDEMPOTENCY_KEY_CONFLICT");
        assertThat(gatewayFactory.gateway("ELECTROCO").paymentRequests()).hasSize(1);
    }

    @Test
    void concurrentDuplicateRequestsCreateOnlyOneHoldAndOneBillerCall() throws Exception {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        int threads = 6;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResult>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                Callable<PaymentResult> task =
                        () -> {
                            ready.countDown();
                            start.await();
                            return orchestrator.pay(
                                    new PayCommand(inquiry.inquiryId(), customerId, null),
                                    "HC1-PARALLEL");
                        };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();

            List<PaymentResult> results = new ArrayList<>();
            for (Future<PaymentResult> f : futures) {
                results.add(f.get());
            }
            assertThat(results)
                    .hasSize(threads)
                    .extracting(PaymentResult::reference)
                    .containsOnly(results.getFirst().reference());
        }

        long holdCount =
                walletService.moneyMoved().stream()
                        .filter(e -> LedgerEntryType.HOLD.name().equals(e.entryType()))
                        .count();
        assertThat(holdCount).isEqualTo(1);
        assertThat(gatewayFactory.gateway("ELECTROCO").paymentRequests()).hasSize(1);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
    }
}
