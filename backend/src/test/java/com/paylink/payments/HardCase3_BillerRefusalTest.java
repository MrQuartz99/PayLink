package com.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.paylink.payments.application.RetryTaskWorker;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentEvent;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Hard Case 3 (Brief section 2.7 / FR-12): When AquaCo refuses a payment, the payment moves to
 * FAILED and then REFUNDED, the full held amount is released back to the customer's available
 * balance, no fee income is credited, the refusal reason is preserved, and PaymentFailed +
 * PaymentRefunded events are published.
 */
class HardCase3_BillerRefusalTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID AQUACO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");

    private FakeWalletService walletService;
    private FakeBillerGatewayFactory gatewayFactory;
    private Map<String, Payment> paymentsByRef;
    private List<Object> publishedEvents;
    private MutableClock clock;

    private UUID customerId;
    private UUID customerWalletId;
    private UUID feeWalletId;

    private PaymentOrchestrator orchestrator;
    private RetryTaskWorker retryWorker;

    @BeforeEach
    void setUp() {
        FakeCatalogService catalogService = new FakeCatalogService();
        FakeCustomerService customerService = new FakeCustomerService();
        walletService = new FakeWalletService();
        FakeFeeService feeService = new FakeFeeService();
        FakeFraudCheckService fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();
        paymentsByRef = new ConcurrentHashMap<>();
        publishedEvents = new ArrayList<>();
        clock = new MutableClock(NOW);

        customerId = UUID.randomUUID();
        customerWalletId = walletService.openWallet(customerId, Money.of("1000.00"));
        feeWalletId = walletService.openWallet(UUID.randomUUID(), Money.zero());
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
        Map<UUID, Payment> paymentsById = new ConcurrentHashMap<>();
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
                        return retryTasks.values().stream()
                                .filter(t -> t.isDue(now))
                                .sorted(Comparator.comparing(RetryTask::runAt))
                                .toList();
                    }

                    @Override
                    public List<RetryTask> findByPaymentId(UUID paymentId) {
                        return retryTasks.values().stream()
                                .filter(t -> t.paymentId().equals(paymentId))
                                .toList();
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
                        publishedEvents::add,
                        TransactionOperations.withoutTransaction(),
                        clock);
        retryWorker =
                new RetryTaskWorker(
                        retryRepo,
                        paymentRepo,
                        gatewayFactory,
                        orchestrator,
                        properties,
                        TransactionOperations.withoutTransaction(),
                        clock);
    }

    @Test
    void aquaCoRefusalTransitionsFailedThenRefundedReleasesHoldAndKeepsReason() {
        gatewayFactory
                .gateway("AQUACO")
                .inquiryAmount(Money.of("200.00"))
                .willRefuse("AQU_AMOUNT_EXCEEDS_BILL", "Amount exceeds bill");
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                AQUACO_SERVICE_ID,
                                Map.of("account_number", "123456789")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "HC3-REF");

        assertThat(result.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(result.reason())
                .contains("AQU_AMOUNT_EXCEEDS_BILL")
                .contains("Amount exceeds bill");

        // Exact lifecycle: INITIATED -> FUNDS_HELD -> SENT_TO_BILLER -> FAILED -> REFUNDED
        Payment saved = paymentsByRef.get(result.reference());
        assertThat(saved.events())
                .extracting(PaymentEvent::toStatus)
                .containsExactly(
                        PaymentStatus.INITIATED,
                        PaymentStatus.FUNDS_HELD,
                        PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.FAILED,
                        PaymentStatus.REFUNDED);
        assertThat(saved.failureReason()).contains("AQU_AMOUNT_EXCEEDS_BILL");

        // Hold placed then released; available balance restored to 1000.00, fee wallet untouched.
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(feeWalletId).available()).isEqualTo(Money.zero());
        assertThat(walletService.moneyMoved())
                .extracting(m -> m.entryType())
                .contains(LedgerEntryType.HOLD.name(), LedgerEntryType.HOLD_RELEASE.name());

        assertThat(publishedEvents)
                .hasSize(2)
                .satisfiesExactly(
                        first -> {
                            assertThat(first).isInstanceOf(PaymentFailed.class);
                            assertThat(((PaymentFailed) first).reason())
                                    .contains("AQU_AMOUNT_EXCEEDS_BILL");
                        },
                        second -> assertThat(second).isInstanceOf(PaymentRefunded.class));
    }

    @Test
    void lateRefusalOnUnknownRetryTransitionsUnknownFailedRefundedAndReleasesHold() {
        gatewayFactory
                .gateway("AQUACO")
                .inquiryAmount(Money.of("200.00"))
                .willTimeout()
                .willRefuse("AQU_AMOUNT_EXCEEDS_BILL", "Amount exceeds bill");
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                AQUACO_SERVICE_ID,
                                Map.of("account_number", "123456789")));

        PaymentResult initial =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "HC3-LATE");
        assertThat(initial.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.of("202.50"));

        clock.advance(Duration.ofMinutes(1));
        assertThat(retryWorker.processDueTasks()).isEqualTo(1);

        Payment saved = paymentsByRef.get(initial.reference());
        assertThat(saved.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(saved.failureReason()).contains("AQU_AMOUNT_EXCEEDS_BILL");
        assertThat(saved.events())
                .extracting(PaymentEvent::toStatus)
                .containsExactly(
                        PaymentStatus.INITIATED,
                        PaymentStatus.FUNDS_HELD,
                        PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.UNKNOWN,
                        PaymentStatus.FAILED,
                        PaymentStatus.REFUNDED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
