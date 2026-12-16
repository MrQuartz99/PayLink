package com.paylink.payments.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.FakeWalletService;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.VerificationLevel;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.catalog.FakeCatalogService;
import com.paylink.fees.FakeFeeService;
import com.paylink.fraud.FakeFraudCheckService;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.FakeBillerGatewayFactory;
import com.paylink.payments.BillInquiryView;
import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundRequestRepository;
import com.paylink.payments.domain.RefundStatus;
import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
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
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/** Tests FR-17 agent pay + 40% commission (once, only on COMPLETED) and FR-27 refunds + audit. */
class AgentCommissionAndRefundServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID ELECTROCO_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final UUID TOPUPNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");

    private FakeWalletService walletService;
    private FakeBillerGatewayFactory gatewayFactory;
    private List<Object> publishedEvents;

    private UUID customerId;
    private UUID customerWalletId;
    private UUID agentId;
    private UUID agentWalletId;
    private UUID feeWalletId;

    private PaymentOrchestrator orchestrator;
    private RefundService refundService;

    @BeforeEach
    void setUp() {
        FakeCatalogService catalogService = new FakeCatalogService();
        FakeCustomerService customerService = new FakeCustomerService();
        walletService = new FakeWalletService();
        FakeFeeService feeService = new FakeFeeService();
        FakeFraudCheckService fraudCheckService = new FakeFraudCheckService();
        gatewayFactory = new FakeBillerGatewayFactory();
        publishedEvents = new ArrayList<>();

        customerId = UUID.randomUUID();
        customerWalletId = walletService.openWallet(customerId, Money.of("1000.00"));
        agentId = UUID.randomUUID();
        agentWalletId = walletService.openWallet(agentId, Money.of("2000.00"));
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
        Map<String, Payment> paymentsByRef = new ConcurrentHashMap<>();
        Map<String, IdempotencyRecord> idempotencies = new ConcurrentHashMap<>();
        Map<UUID, RetryTask> retries = new ConcurrentHashMap<>();
        Map<UUID, RefundRequest> refunds = new ConcurrentHashMap<>();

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
                        retries.put(task.id(), task);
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

        RefundRequestRepository refundRepo =
                new RefundRequestRepository() {
                    @Override
                    public void save(RefundRequest request) {
                        refunds.put(request.paymentId(), request);
                    }

                    @Override
                    public Optional<RefundRequest> findByPaymentId(UUID paymentId) {
                        return Optional.ofNullable(refunds.get(paymentId));
                    }
                };

        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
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
                        fixedClock);
        refundService =
                new RefundService(
                        paymentRepo, refundRepo, walletService, publishedEvents::add, fixedClock);
    }

    @Test
    void fr17AgentEarns40PercentCommissionOnlyOnCompletedAndNeverTwice() {
        gatewayFactory.gateway("TOPUPNET").inquiryAmount(Money.of("200.00")).willAcceptPending();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                TOPUPNET_SERVICE_ID,
                                Map.of("phone_number", "01012345678")));
        // TopUpNet 1.5% of 200.00 = 3.00 fee; 40% commission = 1.20
        assertThat(inquiry.fee()).isEqualTo(Money.of("3.00"));

        PaymentResult pending =
                orchestrator.pay(
                        new PayCommand(inquiry.inquiryId(), customerId, agentId), "AGT-KEY-1");
        assertThat(pending.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);

        // No commission while SENT_TO_BILLER!
        long commissionsBefore =
                walletService.moneyMoved().stream()
                        .filter(e -> LedgerEntryType.COMMISSION.name().equals(e.entryType()))
                        .count();
        assertThat(commissionsBefore).isZero();
        assertThat(walletService.balanceOf(agentWalletId).available())
                .isEqualTo(Money.of("1797.00"));
        assertThat(walletService.balanceOf(agentWalletId).held()).isEqualTo(Money.of("203.00"));

        // Biller confirms -> 40% commission (1.20) credited ONCE; duplicate callback ignored!
        orchestrator.onBillerResult(pending.reference(), BillerOutcome.CONFIRMED, "TOP-1", "Paid");
        orchestrator.onBillerResult(
                pending.reference(), BillerOutcome.CONFIRMED, "TOP-1", "Duplicate");

        long commissionsAfter =
                walletService.moneyMoved().stream()
                        .filter(e -> LedgerEntryType.COMMISSION.name().equals(e.entryType()))
                        .count();
        assertThat(commissionsAfter).isEqualTo(1);
        // 2000.00 - 203.00 + 1.20 = 1798.20
        assertThat(walletService.balanceOf(agentWalletId).available())
                .isEqualTo(Money.of("1798.20"));
        assertThat(walletService.balanceOf(agentWalletId).held()).isEqualTo(Money.zero());
    }

    @Test
    void fr27RefundRequestApprovalCreditsWalletAuditsAndKeepsPaymentCompleted() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        PaymentResult paid =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "REF-K1");
        assertThat(paid.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));

        RefundRequest pending =
                refundService.requestRefund(customerId, paid.reference(), "Duplicate bill");
        assertThat(pending.status()).isEqualTo(RefundStatus.PENDING);

        UUID supportId = UUID.randomUUID();
        RefundRequest approved =
                refundService.approveRefund(
                        paid.reference(), "support", supportId, "SUPPORT", "Verified with biller");
        // Second approval must NOT double-credit or write a second audit entry!
        refundService.approveRefund(
                paid.reference(), "support", supportId, "SUPPORT", "Duplicate click");

        assertThat(approved.status()).isEqualTo(RefundStatus.APPROVED);
        assertThat(orchestrator.findByReference(paid.reference()).orElseThrow().status())
                .isEqualTo(PaymentStatus.COMPLETED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("1000.00"));

        long refundEntries =
                walletService.moneyMoved().stream()
                        .filter(e -> LedgerEntryType.REFUND.name().equals(e.entryType()))
                        .count();
        assertThat(refundEntries).isEqualTo(1);

        List<AdminActionPerformed> auditEvents =
                publishedEvents.stream()
                        .filter(AdminActionPerformed.class::isInstance)
                        .map(AdminActionPerformed.class::cast)
                        .toList();
        assertThat(auditEvents).hasSize(1);
        assertThat(auditEvents.getFirst().action()).isEqualTo("REFUND_APPROVED");
        assertThat(auditEvents.getFirst().actor()).isEqualTo("support");
    }

    @Test
    void fr27RefundDeclineDoesNotCreditWalletAndWritesAudit() {
        gatewayFactory.gateway("ELECTROCO").inquiryAmount(Money.of("350.00")).willConfirm();
        BillInquiryView inquiry =
                orchestrator.inquire(
                        new InquiryCommand(
                                customerId,
                                ELECTROCO_SERVICE_ID,
                                Map.of("meter_number", "12345678901")));
        PaymentResult paid =
                orchestrator.pay(new PayCommand(inquiry.inquiryId(), customerId, null), "REF-K2");

        refundService.requestRefund(customerId, paid.reference(), "Changed mind");
        RefundRequest declined =
                refundService.declineRefund(
                        paid.reference(),
                        "support",
                        UUID.randomUUID(),
                        "SUPPORT",
                        "Electricity bill already settled");

        assertThat(declined.status()).isEqualTo(RefundStatus.DECLINED);
        assertThat(walletService.balanceOf(customerWalletId).available())
                .isEqualTo(Money.of("647.50"));
        assertThat(orchestrator.findByReference(paid.reference()).orElseThrow().status())
                .isEqualTo(PaymentStatus.COMPLETED);
        assertThat(
                        publishedEvents.stream()
                                .filter(AdminActionPerformed.class::isInstance)
                                .map(AdminActionPerformed.class::cast)
                                .toList())
                .singleElement()
                .extracting(AdminActionPerformed::action)
                .isEqualTo("REFUND_DECLINED");
    }
}
