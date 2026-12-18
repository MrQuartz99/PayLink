package com.paylink.payments.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.FakeWalletService;
import com.paylink.accounts.VerificationLevel;
import com.paylink.catalog.FakeCatalogService;
import com.paylink.fees.FakeFeeService;
import com.paylink.fraud.FakeFraudCheckService;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerResultReceived;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.integration.FakeBillerGatewayFactory;
import com.paylink.payments.BillInquiryView;
import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentSentToBiller;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentUnknown;
import com.paylink.payments.PaymentView;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
import com.paylink.payments.domain.RetryTaskStatus;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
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

/** Unit tests for {@link PaymentOrchestrator} running against all 5 module fakes (Issue #35). */
class PaymentOrchestratorTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    private static final UUID ELECTROCO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final UUID AQUACO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final UUID TOPUPNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");
    private static final UUID DISABLED_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000005");

    private FakeCatalogService catalogService;
    private FakeCustomerService customerService;
    private FakeWalletService walletService;
    private FakeFeeService feeService;
    private FakeFraudCheckService fraudCheckService;
    private FakeBillerGatewayFactory gatewayFactory;
    private InMemoryInquiryRepo inquiryRepo;
    private InMemoryPaymentRepo paymentRepo;
    private InMemoryIdempotencyRepo idempotencyRepo;
    private InMemoryRetryTaskRepo retryTaskRepo;
    private List<Object> publishedEvents;
    private MutableClock clock;

    private UUID customerId;
    private UUID customerWalletId;
    private UUID feeWalletId;

    private PaymentOrchestrator orchestrator;
    private RetryTaskWorker retryWorker;
    private BillerResultEventListener callbackListener;

    @BeforeEach
    void setUp() {
        catalogService = new FakeCatalogService();
        customerService = new FakeCustomerService();
        walletService = new FakeWalletService();
        feeService = new FakeFeeService();
        fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();
        inquiryRepo = new InMemoryInquiryRepo();
        paymentRepo = new InMemoryPaymentRepo();
        idempotencyRepo = new InMemoryIdempotencyRepo();
        retryTaskRepo = new InMemoryRetryTaskRepo();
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
                        retryTaskRepo,
                        properties,
                        publishedEvents::add,
                        TransactionOperations.withoutTransaction(),
                        clock);
        retryWorker =
                new RetryTaskWorker(
                        retryTaskRepo,
                        paymentRepo,
                        gatewayFactory,
                        orchestrator,
                        properties,
                        TransactionOperations.withoutTransaction(),
                        clock);
        callbackListener = new BillerResultEventListener(orchestrator);
    }

    @Test
    void fr8InquiryQuotesBillFeeTotalAndExpiryWithoutHoldingMoney() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00"));

        BillInquiryView view =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        assertThat(view.billerCode()).isEqualTo("ELECTROCO");
        assertThat(view.billAmount()).isEqualTo(Money.of("350.00"));
        assertThat(view.fee()).isEqualTo(Money.of("2.50"));
        assertThat(view.total()).isEqualTo(Money.of("352.50"));
        assertThat(view.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));

        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
    }

    @Test
    void fr8InquiryRejectsDisabledServiceMissingInputAndUnavailableBiller() {
        assertThatThrownBy(
                        () ->
                                orchestrator.inquire(
                                        new InquiryCommand(
                                                customerId,
                                                DISABLED_SERVICE_ID,
                                                Map.of("meter_number", "12345678901"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "SERVICE_DISABLED");

        assertThatThrownBy(
                        () ->
                                orchestrator.inquire(
                                        new InquiryCommand(
                                                customerId, ELECTROCO_SERVICE_ID, Map.of())))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SERVICE_INPUT");

        assertThat(gatewayFactory.gateway("ELECTROCO").inquiryRequests()).isEmpty();

        gatewayFactory.gateway("ELECTROCO").inquiryUnavailable();
        assertThatThrownBy(
                        () ->
                                orchestrator.inquire(
                                        new InquiryCommand(
                                                customerId,
                                                ELECTROCO_SERVICE_ID,
                                                Map.of("meter_number", "12345678901"))))
                .isInstanceOf(BillerUnavailableException.class);
    }

    @Test
    void fr9PayHappyPathCapturesHoldCreditsFeeIncomeAndPublishesCompleted() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "K-HAPPY");

        assertThat(result.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(result.total()).isEqualTo(Money.of("352.50"));
        assertThat(result.reason()).isNull();

        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(feeWalletId).available()).isEqualTo(Money.of("2.50"));

        assertThat(outcomeEvents()).hasSize(1);
        assertThat(outcomeEvents().getFirst()).isInstanceOf(PaymentCompleted.class);

        Optional<PaymentView> view = orchestrator.findByReference(result.reference());
        assertThat(view).isPresent();
        assertThat(view.get().status()).isEqualTo(PaymentStatus.COMPLETED);
    }

    @Test
    void fr10IdempotencyReturnsStoredResultOnRepeatAndThrows409OnChangedBody() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inq1 =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        BillInquiryView inq2 =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult first =
                orchestrator.pay(new PayCommand(inq1.inquiryId(), customerId, null), "K-IDEM-1");
        PaymentResult replay =
                orchestrator.pay(new PayCommand(inq1.inquiryId(), customerId, null), "K-IDEM-1");

        assertThat(replay).isEqualTo(first);
        assertThat(gatewayFactory.gateway("ELECTROCO").paymentRequests()).hasSize(1);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));

        assertThatThrownBy(
                        () ->
                                orchestrator.pay(
                                        new PayCommand(inq2.inquiryId(), customerId, null),
                                        "K-IDEM-1"))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "IDEMPOTENCY_KEY_CONFLICT");
    }

    @Test
    void fr9FraudRejectionRejectsPaymentWithoutHoldingFunds() {
        fraudCheckService.rejectWith("DAILY_LIMIT_EXCEEDED", "Daily payment limit exceeded");
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00"));
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "K-FRAUD");

        assertThat(result.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(result.reason()).isEqualTo("Daily payment limit exceeded");
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(gatewayFactory.gateway("ELECTROCO").paymentRequests()).isEmpty();
    }

    @Test
    void fr12InsufficientFundsRejectsPaymentWithoutHoldingFunds() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("2000.00"));
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "K-LOWBAL");

        assertThat(result.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
    }

    @Test
    void fr12BillerRefusalTransitionsFailedThenRefundedAndReleasesHold() {
        gatewayFactory
                .gateway("AQUACO")
                .inquiryAmount(Money.of("150.00"))
                .willRefuse("AQU_AMOUNT_EXCEEDS_BILL", "Amount exceeds bill");
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                AQUACO_SERVICE_ID,
                                Map.of("account_number", "123456789")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "K-REFUSE");

        assertThat(result.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(result.reason()).contains("AQU_AMOUNT_EXCEEDS_BILL");
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(feeWalletId).available()).isEqualTo(Money.zero());
        assertThat(outcomeEvents())
                .hasSize(2)
                .satisfiesExactly(
                        first -> assertThat(first).isInstanceOf(PaymentFailed.class),
                        second -> assertThat(second).isInstanceOf(PaymentRefunded.class));
    }

    @Test
    void fr13BillerTimeoutBecomesUnknownAndKeepsFundsHeldWithoutAutoRefund() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willTimeout();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null), "K-TIMEOUT");

        assertThat(result.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.of("352.50"));
        assertThat(outcomeEvents()).isEmpty();
        assertThat(publishedEvents)
                .hasExactlyElementsOfTypes(PaymentSentToBiller.class, PaymentUnknown.class);
    }

    @Test
    void fr14AsyncPendingStaysSentToBillerWithHoldKept() {
        gatewayFactory.gateway("TOPUPNET").inquiryAmount(Money.of("100.00")).willAcceptPending();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                TOPUPNET_SERVICE_ID,
                                Map.of("phone_number", "01012345678")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "K-ASYNC");

        assertThat(result.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.of("101.50"));

        orchestrator.onBillerResult(
                result.reference(), BillerOutcome.CONFIRMED, "TOP-REF-42", "TopUpNet confirmed");
        Payment settled = paymentRepo.findByReference(result.reference()).orElseThrow();
        assertThat(settled.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(settled.billerReference()).isEqualTo("TOP-REF-42");
    }

    @Test
    void fr19VelocityLimitAllowsFivePaymentsAndBlocksCustomerOnSixth() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("10.00")).willConfirm();
        for (int i = 1; i <= 5; i++) {
            BillInquiryView inquiry =
                    orchestrator.inquire(
                            new InquiryCommand(
                                    customerId,
                                    ELECTROCO_SERVICE_ID,
                                    Map.of("meter_number", "12345678901")));
            PaymentResult res =
                    orchestrator.pay(
                            new PayCommand(inquiry.inquiryId(), customerId, null), "K-VEL-" + i);
            assertThat(res.status()).isEqualTo(PaymentStatus.COMPLETED);
        }
        assertThat(customerService.profileOf(customerId).blockedUntil()).isNull();

        BillInquiryView sixthInquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        PaymentResult sixth =
                orchestrator.pay(
                        new PayCommand(sixthInquiry.inquiryId(), customerId, null), "K-VEL-6");

        assertThat(sixth.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(customerService.profileOf(customerId).blockedUntil())
                .isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    void expiredInquiryIsRejected() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00"));
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        clock.advance(Duration.ofMinutes(16));

        assertThatThrownBy(
                        () ->
                                orchestrator.pay(
                                        new PayCommand(inquiry.inquiryId(), customerId, null),
                                        "K-EXP"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INQUIRY_EXPIRED");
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

    private static final class InMemoryInquiryRepo implements BillInquiryRepository {
        private final Map<UUID, BillInquiry> store = new ConcurrentHashMap<>();

        @Override
        public void save(BillInquiry inquiry) {
            store.put(inquiry.id(), inquiry);
        }

        @Override
        public Optional<BillInquiry> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }
    }

    private static final class InMemoryPaymentRepo implements PaymentRepository {
        private final Map<UUID, Payment> byId = new ConcurrentHashMap<>();
        private final Map<String, Payment> byRef = new ConcurrentHashMap<>();

        @Override
        public void save(Payment payment) {
            byId.put(payment.id(), payment);
            byRef.put(payment.reference(), payment);
            payment.clearUncommittedEvents();
        }

        @Override
        public Optional<Payment> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Payment> findByReference(String reference) {
            return Optional.ofNullable(byRef.get(reference));
        }

        @Override
        public Money sumPaidOrInFlightSince(UUID customerId, Instant since) {
            return byId.values().stream()
                    .filter(p -> p.customerId().equals(customerId))
                    .filter(p -> !p.createdAt().isBefore(since))
                    .filter(
                            p ->
                                    p.status() == PaymentStatus.FUNDS_HELD
                                            || p.status() == PaymentStatus.SENT_TO_BILLER
                                            || p.status() == PaymentStatus.UNKNOWN
                                            || p.status() == PaymentStatus.COMPLETED)
                    .map(Payment::billAmount)
                    .reduce(Money.zero(), Money::add);
        }

        @Override
        public int countRecentPaymentsSince(UUID customerId, Instant since) {
            return (int)
                    byId.values().stream()
                            .filter(p -> p.customerId().equals(customerId))
                            .filter(p -> !p.createdAt().isBefore(since))
                            .filter(p -> p.status() != PaymentStatus.REJECTED)
                            .count();
        }

        @Override
        public List<Payment> findByCustomerId(UUID customerId, int page, int size) {
            return byId.values().stream().filter(p -> p.customerId().equals(customerId)).toList();
        }

        @Override
        public long countByCustomerId(UUID customerId) {
            return byId.values().stream().filter(p -> p.customerId().equals(customerId)).count();
        }
    }

    @Test
    void fr13TimeoutSchedulesRetriesAt1m5m15mAndExhaustsWithoutAutoRefund() {
        gatewayFactory
                .gateway("ELECTROCO")
                .inquiryAmount(Money.of("350.00"))
                .willTimeout()
                .willTimeout()
                .willTimeout()
                .willTimeout();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null), "K-RETRY-EXHAUST");
        assertThat(result.status()).isEqualTo(PaymentStatus.UNKNOWN);

        UUID paymentId = orchestrator.findByReference(result.reference()).orElseThrow().id();
        assertThat(retryTaskRepo.findByPaymentId(paymentId)).hasSize(1);
        assertThat(retryWorker.processDueTasks()).isZero();

        // Attempt 1 at +1 min
        clock.advance(Duration.ofMinutes(1));
        assertThat(retryWorker.processDueTasks()).isEqualTo(1);
        assertThat(retryTaskRepo.findByPaymentId(paymentId)).hasSize(2);

        // Attempt 2 at +5 min
        clock.advance(Duration.ofMinutes(5));
        assertThat(retryWorker.processDueTasks()).isEqualTo(1);
        assertThat(retryTaskRepo.findByPaymentId(paymentId)).hasSize(3);

        // Attempt 3 at +15 min -> exhausted, payment STILL UNKNOWN with hold kept!
        clock.advance(Duration.ofMinutes(15));
        assertThat(retryWorker.processDueTasks()).isEqualTo(1);

        List<RetryTask> allTasks = retryTaskRepo.findByPaymentId(paymentId);
        assertThat(allTasks)
                .extracting(RetryTask::attempt, RetryTask::status)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, RetryTaskStatus.DONE),
                        org.assertj.core.groups.Tuple.tuple(2, RetryTaskStatus.DONE),
                        org.assertj.core.groups.Tuple.tuple(3, RetryTaskStatus.EXHAUSTED));

        assertThat(orchestrator.findByReference(result.reference()).orElseThrow().status())
                .isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.of("352.50"));
        assertThat(outcomeEvents()).isEmpty();
    }

    @Test
    void fr13RetryCompletesUnknownPaymentWhenQueryStatusConfirms() {
        gatewayFactory
                .gateway("ELECTROCO")
                .inquiryAmount(Money.of("350.00"))
                .willTimeout()
                .willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null), "K-RETRY-OK");
        assertThat(result.status()).isEqualTo(PaymentStatus.UNKNOWN);

        clock.advance(Duration.ofMinutes(1));
        assertThat(retryWorker.processDueTasks()).isEqualTo(1);

        assertThat(orchestrator.findByReference(result.reference()).orElseThrow().status())
                .isEqualTo(PaymentStatus.COMPLETED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(feeWalletId).available()).isEqualTo(Money.of("2.50"));
        assertThat(outcomeEvents()).singleElement().isInstanceOf(PaymentCompleted.class);
    }

    @Test
    void fr14BillerResultEventListenerAppliesOnceCancelsRetriesAndRejectsUnknownRef() {
        gatewayFactory.gateway("TOPUPNET").inquiryAmount(Money.of("100.00")).willAcceptPending();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                TOPUPNET_SERVICE_ID,
                                Map.of("phone_number", "01012345678")));

        PaymentResult result =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, null), "K-CALLBACK");
        assertThat(result.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);

        BillerResultReceived confirmed =
                new BillerResultReceived(
                        result.reference(),
                        "TOPUPNET",
                        BillerOutcome.CONFIRMED,
                        "TOP-REF-1",
                        null,
                        "Top-up delivered",
                        clock.instant());
        callbackListener.on(confirmed);
        // Duplicate callback (even with conflicting outcome) is ignored cleanly.
        callbackListener.on(
                new BillerResultReceived(
                        result.reference(),
                        "TOPUPNET",
                        BillerOutcome.REFUSED,
                        "TOP-REF-1",
                        "ERR",
                        "Duplicate",
                        clock.instant()));

        assertThat(orchestrator.findByReference(result.reference()).orElseThrow().status())
                .isEqualTo(PaymentStatus.COMPLETED);
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(outcomeEvents()).hasSize(1);

        assertThatThrownBy(
                        () ->
                                callbackListener.on(
                                        new BillerResultReceived(
                                                "PAY-UNKNOWN-REF",
                                                "TOPUPNET",
                                                BillerOutcome.CONFIRMED,
                                                "TOP-99",
                                                null,
                                                "Orphan callback",
                                                clock.instant())))
                .isInstanceOf(NotFoundException.class)
                .hasFieldOrPropertyWithValue("code", "PAYMENT_NOT_FOUND");
    }

    private static final class InMemoryIdempotencyRepo implements IdempotencyRepository {
        private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();

        @Override
        public Optional<IdempotencyRecord> findByKey(String idempotencyKey) {
            return Optional.ofNullable(store.get(idempotencyKey));
        }

        @Override
        public void save(IdempotencyRecord record) {
            store.put(record.idempotencyKey(), record);
        }
    }

    private static final class InMemoryRetryTaskRepo implements RetryTaskRepository {
        private final Map<UUID, RetryTask> store = new ConcurrentHashMap<>();

        @Override
        public void save(RetryTask task) {
            store.put(task.id(), task);
        }

        @Override
        public List<RetryTask> findDuePending(Instant now) {
            return store.values().stream()
                    .filter(t -> t.isDue(now))
                    .sorted(Comparator.comparing(RetryTask::runAt))
                    .toList();
        }

        @Override
        public List<RetryTask> findByPaymentId(UUID paymentId) {
            return store.values().stream()
                    .filter(t -> t.paymentId().equals(paymentId))
                    .sorted(Comparator.comparingInt(RetryTask::attempt))
                    .toList();
        }

        @Override
        public void cancelPendingForPayment(UUID paymentId, Instant now) {
            store.values().stream()
                    .filter(
                            t ->
                                    t.paymentId().equals(paymentId)
                                            && t.status() == RetryTaskStatus.PENDING)
                    .forEach(t -> t.markCancelled(now));
        }
    }

    /** Final-outcome events only; lifecycle events (sent to biller, unknown) are left out. */
    private List<Object> outcomeEvents() {
        return publishedEvents.stream()
                .filter(e -> !(e instanceof PaymentSentToBiller) && !(e instanceof PaymentUnknown))
                .toList();
    }
}
