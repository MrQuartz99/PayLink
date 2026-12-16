package com.paylink.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.FakeWalletService;
import com.paylink.accounts.VerificationLevel;
import com.paylink.catalog.FakeCatalogService;
import com.paylink.fees.FakeFeeService;
import com.paylink.fraud.FakeFraudCheckService;
import com.paylink.integration.FakeBillerGatewayFactory;
import com.paylink.notifications.NotificationTestSupport.InMemoryDeliveryRepository;
import com.paylink.notifications.NotificationTestSupport.InMemoryOutboxRepository;
import com.paylink.notifications.NotificationTestSupport.InMemoryTemplateRepository;
import com.paylink.notifications.NotificationTestSupport.MutableClock;
import com.paylink.notifications.application.DirectOutboxMessageTransport;
import com.paylink.notifications.application.NotificationDispatcher;
import com.paylink.notifications.application.NotificationMessageCodec;
import com.paylink.notifications.application.NotificationOutboxRelay;
import com.paylink.notifications.application.NotificationOutboxWriter;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.OutboxStatus;
import com.paylink.notifications.domain.TemplateRenderer;
import com.paylink.payments.BillInquiryView;
import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentStatus;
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
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hard Case 5 (Brief section 2.7 / FR-22, FR-23 / NFR-3): when the SMS provider is down, the
 * payment still completes and commits, the SMS is attempted 3 times and then marked UNDELIVERED
 * with its failure details, push is still delivered, and no further retries occur.
 */
class HardCase5_SmsProviderDownTest {

    private static final UUID ELECTROCO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");

    private FakeWalletService walletService;
    private FakeBillerGatewayFactory gatewayFactory;
    private Map<String, Payment> paymentsByReference;
    private MutableClock clock;
    private UUID customerId;
    private UUID customerWalletId;
    private UUID feeWalletId;

    private PaymentOrchestrator orchestrator;
    private InMemoryOutboxRepository outboxRepository;
    private InMemoryDeliveryRepository deliveryRepository;
    private NotificationMessageCodec codec;
    private NotificationOutboxRelay relay;
    private NotificationDispatcher dispatcher;
    private AtomicInteger smsAttempts;
    private List<String> pushMessages;

    @BeforeEach
    void setUp() {
        FakeCatalogService catalogService = new FakeCatalogService();
        FakeCustomerService customerService = new FakeCustomerService();
        walletService = new FakeWalletService();
        FakeFeeService feeService = new FakeFeeService();
        FakeFraudCheckService fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();
        paymentsByReference = new ConcurrentHashMap<>();
        clock = new MutableClock(NotificationTestSupport.NOW);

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

        PaymentsProperties paymentsProperties =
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

        BillInquiryRepository inquiryRepository =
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

        PaymentRepository paymentRepository =
                new PaymentRepository() {
                    @Override
                    public void save(Payment payment) {
                        paymentsById.put(payment.id(), payment);
                        paymentsByReference.put(payment.reference(), payment);
                        payment.clearUncommittedEvents();
                    }

                    @Override
                    public Optional<Payment> findById(UUID id) {
                        return Optional.ofNullable(paymentsById.get(id));
                    }

                    @Override
                    public Optional<Payment> findByReference(String reference) {
                        return Optional.ofNullable(paymentsByReference.get(reference));
                    }

                    @Override
                    public Money sumPaidOrInFlightSince(UUID cid, java.time.Instant since) {
                        return Money.zero();
                    }

                    @Override
                    public int countRecentPaymentsSince(UUID cid, java.time.Instant since) {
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

        IdempotencyRepository idempotencyRepository =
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

        RetryTaskRepository retryTaskRepository =
                new RetryTaskRepository() {
                    @Override
                    public void save(RetryTask task) {
                        retryTasks.put(task.id(), task);
                    }

                    @Override
                    public List<RetryTask> findDuePending(java.time.Instant now) {
                        return retryTasks.values().stream()
                                .filter(task -> task.isDue(now))
                                .sorted(Comparator.comparing(RetryTask::runAt))
                                .toList();
                    }

                    @Override
                    public List<RetryTask> findByPaymentId(UUID paymentId) {
                        return retryTasks.values().stream()
                                .filter(task -> task.paymentId().equals(paymentId))
                                .toList();
                    }

                    @Override
                    public void cancelPendingForPayment(UUID paymentId, java.time.Instant now) {
                        retryTasks.values().stream()
                                .filter(
                                        task ->
                                                task.paymentId().equals(paymentId)
                                                        && task.status() == RetryTaskStatus.PENDING)
                                .forEach(task -> task.markCancelled(now));
                    }
                };

        outboxRepository = new InMemoryOutboxRepository();
        deliveryRepository = new InMemoryDeliveryRepository();
        codec = new NotificationMessageCodec(JsonMapper.builder().build());
        NotificationOutboxWriter outboxWriter =
                new NotificationOutboxWriter(outboxRepository, codec, clock);

        smsAttempts = new AtomicInteger();
        pushMessages = new ArrayList<>();
        dispatcher =
                new NotificationDispatcher(
                        new InMemoryTemplateRepository(),
                        new TemplateRenderer(),
                        deliveryRepository,
                        (recipient, body) -> {
                            smsAttempts.incrementAndGet();
                            throw new IllegalStateException("SMS provider is down");
                        },
                        (recipient, body) -> pushMessages.add(recipient + "|" + body),
                        customerService,
                        catalogService,
                        NotificationTestSupport.properties(false),
                        clock);
        relay =
                new NotificationOutboxRelay(
                        outboxRepository,
                        codec,
                        new DirectOutboxMessageTransport(dispatcher),
                        NotificationTestSupport.properties(false),
                        clock);

        orchestrator =
                new PaymentOrchestrator(
                        catalogService,
                        customerService,
                        walletService,
                        feeService,
                        fraudCheckService,
                        gatewayFactory,
                        inquiryRepository,
                        paymentRepository,
                        idempotencyRepository,
                        retryTaskRepository,
                        paymentsProperties,
                        event -> {
                            if (event instanceof PaymentCompleted completed) {
                                outboxWriter.on(completed);
                            }
                        },
                        TransactionOperations.withoutTransaction(),
                        clock);
    }

    @Test
    void paymentCompletesWhileSmsProviderDownAndSmsBecomesUndeliveredAfterThreeAttempts() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));

        PaymentResult result =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "HC5-REF");

        // Payment is committed and COMPLETED before any notification delivery runs.
        assertThat(result.status()).isEqualTo(PaymentStatus.COMPLETED);
        Payment saved = paymentsByReference.get(result.reference());
        assertThat(saved.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(walletService.balanceOf(customerWalletId).held()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(feeWalletId).available()).isEqualTo(Money.of("2.50"));
        assertThat(smsAttempts.get()).isZero();
        assertThat(outboxRepository.all()).hasSize(1);
        NotificationOutboxEntry pending = outboxRepository.all().getFirst();
        assertThat(pending.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(pending.eventType()).isEqualTo(NotificationTemplateCodes.PAYMENT_COMPLETED);

        assertThat(relay.relayPending()).isEqualTo(1);

        NotificationOutboxEntry published = outboxRepository.all().getFirst();
        assertThat(published.status()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(published.publishedAt()).isNotNull();

        NotificationDelivery sms =
                deliveryRepository.forChannel(pending.eventId(), NotificationChannel.SMS);
        assertThat(smsAttempts.get()).isEqualTo(3);
        assertThat(sms.status()).isEqualTo(DeliveryStatus.UNDELIVERED);
        assertThat(sms.attemptCount()).isEqualTo(3);
        assertThat(sms.lastError()).contains("SMS provider is down");
        assertThat(sms.recipient()).isEqualTo("01012345678");
        assertThat(sms.body())
                .contains(result.reference())
                .contains("ElectroCo")
                .contains("350.00 EGP")
                .contains("2.50 EGP")
                .contains("352.50 EGP");

        NotificationDelivery push =
                deliveryRepository.forChannel(pending.eventId(), NotificationChannel.PUSH);
        assertThat(push.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(push.attemptCount()).isEqualTo(1);
        assertThat(pushMessages).hasSize(1);
        assertThat(pushMessages.getFirst()).contains(result.reference()).contains("ElectroCo");

        // The payment remains COMPLETED and no further SMS retries happen after UNDELIVERED.
        assertThat(paymentsByReference.get(result.reference()).status())
                .isEqualTo(PaymentStatus.COMPLETED);
        assertThat(relay.relayPending()).isZero();
        NotificationMessage redelivered = codec.decode(published.payload());
        dispatcher.handle(redelivered);
        assertThat(smsAttempts.get()).isEqualTo(3);
        assertThat(pushMessages).hasSize(1);
    }
}
