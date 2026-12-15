package com.paylink.payments;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.FakeWalletService;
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
import com.paylink.payments.domain.RetryTaskStatus;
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
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.transaction.support.TransactionOperations;

/** Verifies the real {@link PaymentOrchestrator} satisfies {@link PaymentServiceContract}. */
class PaymentOrchestratorContractTest extends PaymentServiceContract {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID TOPUPNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");

    private FakeBillerGatewayFactory gatewayFactory;
    private UUID customerId;
    private PaymentOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        FakeCatalogService catalogService = new FakeCatalogService();
        FakeCustomerService customerService = new FakeCustomerService();
        FakeWalletService walletService = new FakeWalletService();
        FakeFeeService feeService = new FakeFeeService();
        FakeFraudCheckService fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();

        customerId = UUID.randomUUID();
        UUID walletId = walletService.openWallet(customerId, Money.of("5000.00"));
        UUID feeWalletId = walletService.openWallet(UUID.randomUUID(), Money.zero());
        customerService.add(
                new CustomerProfile(
                        customerId,
                        "Contract Customer",
                        "01012345678",
                        VerificationLevel.BASIC,
                        null,
                        walletId));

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
        Map<UUID, Payment> paymentsById = new ConcurrentHashMap<>();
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

        IdempotencyRepository idempotencyRepo =
                new IdempotencyRepository() {
                    @Override
                    public Optional<IdempotencyRecord> findByKey(String key) {
                        return Optional.ofNullable(idempotencies.get(key));
                    }

                    @Override
                    public void save(IdempotencyRecord record) {
                        idempotencies.put(record.idempotencyKey(), record);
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
                        return new ArrayList<>(retryTasks.values());
                    }

                    @Override
                    public void cancelPendingForPayment(UUID paymentId, Instant now) {
                        retryTasks.values().stream()
                                .filter(
                                        t ->
                                                t.paymentId().equals(paymentId)
                                                        && t.status() == RetryTaskStatus.PENDING)
                                .forEach(t -> t.markCancelled(now));
                    }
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

    @Override
    protected PaymentService paymentService() {
        return orchestrator;
    }

    @Override
    protected String seedSentToBillerPayment() {
        gatewayFactory.gateway("TOPUPNET").inquiryAmount(Money.of("100.00")).willAcceptPending();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                TOPUPNET_SERVICE_ID,
                                Map.of("phone_number", "01012345678")));
        PaymentResult result =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null),
                        "CONTRACT-" + UUID.randomUUID());
        return result.reference();
    }
}
