package com.paylink.payments.application;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.accounts.InsufficientFundsException;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletService;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.fees.FeeService;
import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudCheckService;
import com.paylink.fraud.FraudResult;
import com.paylink.integration.BillInquiryRequest;
import com.paylink.integration.BillInquiryResponse;
import com.paylink.integration.BillPaymentRequest;
import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerGatewayFactory;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.payments.BillInquiryView;
import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentSentToBiller;
import com.paylink.payments.PaymentService;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentUnknown;
import com.paylink.payments.PaymentView;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import com.paylink.payments.domain.InputValidator;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.PaymentRequestHasher;
import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Application orchestrator implementing {@link PaymentService}: coordinates inquiry (FR-8),
 * idempotent bill payment with fraud/hold/biller/settlement (FR-9, FR-10, FR-12), and biller result
 * application.
 */
@Service
public class PaymentOrchestrator implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentOrchestrator.class);
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 80;

    private final CatalogService catalogService;
    private final CustomerService customerService;
    private final WalletService walletService;
    private final FeeService feeService;
    private final FraudCheckService fraudCheckService;
    private final BillerGatewayFactory billerGatewayFactory;
    private final BillInquiryRepository inquiryRepository;
    private final PaymentRepository paymentRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final RetryTaskRepository retryTaskRepository;
    private final PaymentsProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactionOperations;
    private final Clock clock;

    public PaymentOrchestrator(
            CatalogService catalogService,
            CustomerService customerService,
            WalletService walletService,
            FeeService feeService,
            FraudCheckService fraudCheckService,
            BillerGatewayFactory billerGatewayFactory,
            BillInquiryRepository inquiryRepository,
            PaymentRepository paymentRepository,
            IdempotencyRepository idempotencyRepository,
            RetryTaskRepository retryTaskRepository,
            PaymentsProperties properties,
            ApplicationEventPublisher eventPublisher,
            TransactionOperations transactionOperations,
            Clock clock) {
        this.catalogService = catalogService;
        this.customerService = customerService;
        this.walletService = walletService;
        this.feeService = feeService;
        this.fraudCheckService = fraudCheckService;
        this.billerGatewayFactory = billerGatewayFactory;
        this.inquiryRepository = inquiryRepository;
        this.paymentRepository = paymentRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.retryTaskRepository = retryTaskRepository;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.transactionOperations = transactionOperations;
        this.clock = clock;
    }

    @Override
    @Transactional
    public BillInquiryView inquire(InquiryCommand cmd) {
        BillInquiry inquiry = inquireDetails(cmd);
        return new BillInquiryView(
                inquiry.id(),
                inquiry.serviceId(),
                inquiry.billerCode(),
                inquiry.billAmount(),
                inquiry.fee(),
                inquiry.total(),
                inquiry.expiresAt());
    }

    /** Executes FR-8 bill inquiry and returns the full domain record including customer name. */
    @Transactional
    public BillInquiry inquireDetails(InquiryCommand cmd) {
        Objects.requireNonNull(cmd, "cmd must not be null");
        Objects.requireNonNull(cmd.customerId(), "customerId must not be null");
        Objects.requireNonNull(cmd.serviceId(), "serviceId must not be null");

        ServiceInfo service = catalogService.getService(cmd.serviceId());
        Map<String, String> inputs = cmd.inputs() == null ? Map.of() : Map.copyOf(cmd.inputs());
        String accountNumber = InputValidator.validateServiceAndInputs(service, inputs);

        Instant now = clock.instant();
        UUID inquiryId = UUID.randomUUID();
        String inquiryRef = generateRef("INQ", inquiryId);

        BillerGateway gateway = billerGatewayFactory.forBiller(service.billerCode());
        BillInquiryResponse billerResponse =
                gateway.inquire(new BillInquiryRequest(inquiryRef, service.code(), inputs));

        Money billAmount = billerResponse.amountDue();
        InputValidator.validateAmountBounds(service, billAmount);

        Money fee = feeService.quote(service.id(), billAmount, now);
        Money total = billAmount.add(fee);
        Instant expiresAt = now.plus(properties.inquiryTtl());

        BillInquiry inquiry =
                new BillInquiry(
                        inquiryId,
                        inquiryRef,
                        cmd.customerId(),
                        service.id(),
                        service.billerCode(),
                        accountNumber,
                        billerResponse.customerName(),
                        inputs,
                        billAmount,
                        fee,
                        total,
                        expiresAt,
                        now);
        inquiryRepository.save(inquiry);
        return inquiry;
    }

    @Override
    public PaymentResult pay(PayCommand cmd, String idempotencyKey) {
        Objects.requireNonNull(cmd, "cmd must not be null");
        Objects.requireNonNull(cmd.inquiryId(), "inquiryId must not be null");
        Objects.requireNonNull(cmd.customerId(), "customerId must not be null");
        validateIdempotencyKey(idempotencyKey);

        String requestHash = PaymentRequestHasher.hash(cmd);
        PreparedPayment prepared;
        try {
            prepared =
                    transactionOperations.execute(
                            status -> preparePayment(cmd, idempotencyKey, requestHash));
        } catch (DataIntegrityViolationException ex) {
            return replayAfterDuplicateKey(idempotencyKey, requestHash, ex);
        } catch (InsufficientFundsException ex) {
            return recordInsufficientFundsRejection(cmd, idempotencyKey, requestHash, ex);
        }

        if (prepared.result() != null) {
            return prepared.result();
        }

        // Biller HTTP call runs outside any DB transaction so wallet row locks are released
        // and the hold + idempotency record remain committed even if settlement later fails.
        BillPaymentResponse billerResponse =
                invokeBillerPay(prepared.paymentRef(), prepared.service(), prepared.inquiry());

        return transactionOperations.execute(
                status -> settlePayment(prepared.paymentId(), billerResponse));
    }

    private PreparedPayment preparePayment(
            PayCommand cmd, String idempotencyKey, String requestHash) {
        Optional<IdempotencyRecord> existingRecord =
                idempotencyRepository.findByKey(idempotencyKey);
        if (existingRecord.isPresent()) {
            return PreparedPayment.finished(replayIdempotent(existingRecord.get(), requestHash));
        }

        Instant now = clock.instant();
        BillInquiry inquiry =
                inquiryRepository
                        .findById(cmd.inquiryId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "INQUIRY_NOT_FOUND",
                                                "Bill inquiry not found: " + cmd.inquiryId()));

        if (!inquiry.customerId().equals(cmd.customerId())) {
            throw new BusinessRuleException(
                    "INQUIRY_CUSTOMER_MISMATCH", "Inquiry does not belong to the customer");
        }
        if (inquiry.isExpired(now)) {
            throw new BusinessRuleException(
                    "INQUIRY_EXPIRED", "Bill inquiry has expired; please inquire again");
        }

        ServiceInfo service = catalogService.getService(inquiry.serviceId());
        if (!service.billerActive() || !service.active()) {
            throw new BusinessRuleException(
                    "SERVICE_DISABLED",
                    "Service " + service.name() + " (" + service.billerCode() + ") is disabled");
        }

        CustomerProfile customer = customerService.profileOf(cmd.customerId());
        UUID payerWalletId =
                cmd.agentId() != null
                        ? walletService.walletIdOf(cmd.agentId())
                        : customer.walletId();

        // Check fraud BEFORE saving the new payment so the velocity count excludes it.
        FraudResult fraud = checkFraud(customer, inquiry.billAmount(), now);

        UUID paymentId = UUID.randomUUID();
        String paymentRef = generateRef("PAY", paymentId);
        Payment payment =
                Payment.initiate(
                        paymentId,
                        paymentRef,
                        inquiry.id(),
                        payerWalletId,
                        customer.id(),
                        cmd.agentId(),
                        inquiry.serviceId(),
                        inquiry.billerCode(),
                        inquiry.accountNumber(),
                        inquiry.billAmount(),
                        inquiry.fee(),
                        inquiry.total(),
                        now);

        if (!fraud.passed()) {
            payment.reject(fraud.reason(), now);
            paymentRepository.save(payment);
            idempotencyRepository.save(
                    new IdempotencyRecord(
                            UUID.randomUUID(), idempotencyKey, requestHash, payment.id(), now));
            if (fraud.blockFor() != null) {
                customerService.blockUntil(
                        customer.id(), now.plus(fraud.blockFor()), fraud.reason());
            }
            return PreparedPayment.finished(toResult(payment));
        }

        paymentRepository.save(payment);
        idempotencyRepository.save(
                new IdempotencyRecord(
                        UUID.randomUUID(), idempotencyKey, requestHash, payment.id(), now));

        // Do not swallow InsufficientFundsException inside this transaction: WalletService.hold is
        // @Transactional and marks the shared transaction rollback-only on RuntimeException.
        UUID holdId = walletService.hold(payerWalletId, inquiry.total(), payment.reference());

        payment.markFundsHeld(holdId, now);
        payment.markSentToBiller(now);
        paymentRepository.save(payment);
        eventPublisher.publishEvent(
                new PaymentSentToBiller(
                        payment.reference(),
                        payment.id(),
                        payment.customerId(),
                        payment.agentId(),
                        payment.billerCode(),
                        payment.billAmount(),
                        payment.fee(),
                        payment.total(),
                        now));
        return PreparedPayment.readyToSend(payment.id(), payment.reference(), service, inquiry);
    }

    private PaymentResult settlePayment(UUID paymentId, BillPaymentResponse billerResponse) {
        Payment payment =
                paymentRepository
                        .findById(paymentId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + paymentId));
        if (payment.isFinal()) {
            return toResult(payment);
        }
        applyBillerOutcome(payment, billerResponse, clock.instant());
        return toResult(payment);
    }

    private PaymentResult recordInsufficientFundsRejection(
            PayCommand cmd,
            String idempotencyKey,
            String requestHash,
            InsufficientFundsException ex) {
        try {
            return transactionOperations.execute(
                    status ->
                            persistInsufficientFundsRejection(
                                    cmd, idempotencyKey, requestHash, ex));
        } catch (DataIntegrityViolationException dup) {
            return replayAfterDuplicateKey(idempotencyKey, requestHash, dup);
        }
    }

    private PaymentResult persistInsufficientFundsRejection(
            PayCommand cmd,
            String idempotencyKey,
            String requestHash,
            InsufficientFundsException ex) {
        Instant now = clock.instant();
        Optional<IdempotencyRecord> existing = idempotencyRepository.findByKey(idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.matchesHash(requestHash)) {
                throw new ConflictException(
                        "IDEMPOTENCY_KEY_CONFLICT",
                        "Idempotency-Key was already used for a different request");
            }
            Payment existingPayment =
                    paymentRepository
                            .findById(record.paymentId())
                            .orElseThrow(
                                    () ->
                                            new NotFoundException(
                                                    "PAYMENT_NOT_FOUND",
                                                    "Payment not found for idempotency record: "
                                                            + record.paymentId()));
            if (existingPayment.status() == PaymentStatus.INITIATED) {
                existingPayment.reject(ex.getMessage(), now);
                paymentRepository.save(existingPayment);
            }
            return toResult(existingPayment);
        }

        BillInquiry inquiry =
                inquiryRepository
                        .findById(cmd.inquiryId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "INQUIRY_NOT_FOUND",
                                                "Bill inquiry not found: " + cmd.inquiryId()));
        CustomerProfile customer = customerService.profileOf(cmd.customerId());
        UUID payerWalletId =
                cmd.agentId() != null
                        ? walletService.walletIdOf(cmd.agentId())
                        : customer.walletId();

        UUID paymentId = UUID.randomUUID();
        String paymentRef = generateRef("PAY", paymentId);
        Payment payment =
                Payment.initiate(
                        paymentId,
                        paymentRef,
                        inquiry.id(),
                        payerWalletId,
                        customer.id(),
                        cmd.agentId(),
                        inquiry.serviceId(),
                        inquiry.billerCode(),
                        inquiry.accountNumber(),
                        inquiry.billAmount(),
                        inquiry.fee(),
                        inquiry.total(),
                        now);
        payment.reject(ex.getMessage(), now);
        paymentRepository.save(payment);
        idempotencyRepository.save(
                new IdempotencyRecord(
                        UUID.randomUUID(), idempotencyKey, requestHash, payment.id(), now));
        return toResult(payment);
    }

    private PaymentResult replayAfterDuplicateKey(
            String idempotencyKey, String requestHash, DataIntegrityViolationException original) {
        Optional<IdempotencyRecord> existing =
                transactionOperations.execute(
                        status -> idempotencyRepository.findByKey(idempotencyKey));
        if (existing == null || existing.isEmpty()) {
            throw original;
        }
        return transactionOperations.execute(
                status -> replayIdempotent(existing.get(), requestHash));
    }

    private record PreparedPayment(
            PaymentResult result,
            UUID paymentId,
            String paymentRef,
            ServiceInfo service,
            BillInquiry inquiry) {

        static PreparedPayment finished(PaymentResult result) {
            return new PreparedPayment(result, null, null, null, null);
        }

        static PreparedPayment readyToSend(
                UUID paymentId, String paymentRef, ServiceInfo service, BillInquiry inquiry) {
            return new PreparedPayment(null, paymentId, paymentRef, service, inquiry);
        }
    }

    @Override
    @Transactional
    public void onBillerResult(
            String paymentRef, BillerOutcome outcome, String billerReference, String reason) {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");

        Payment payment =
                paymentRepository
                        .findByReferenceForUpdate(paymentRef)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + paymentRef));

        if (payment.isFinal()) {
            log.info(
                    "Ignored duplicate biller result {} for finalized payment {} (status={})",
                    outcome,
                    paymentRef,
                    payment.status());
            return;
        }
        String effectiveBillerRef =
                billerReference != null ? billerReference : payment.billerReference();
        applyBillerOutcome(
                payment,
                new BillPaymentResponse(outcome, effectiveBillerRef, null, reason),
                clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PaymentView> findByReference(String paymentRef) {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        return paymentRepository.findByReference(paymentRef).map(PaymentOrchestrator::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentView> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        Objects.requireNonNull(startInclusive, "startInclusive must not be null");
        Objects.requireNonNull(endExclusive, "endExclusive must not be null");
        return paymentRepository.findCreatedBetween(startInclusive, endExclusive).stream()
                .map(PaymentOrchestrator::toView)
                .toList();
    }

    private PaymentResult replayIdempotent(IdempotencyRecord record, String requestHash) {
        if (!record.matchesHash(requestHash)) {
            throw new ConflictException(
                    "IDEMPOTENCY_KEY_CONFLICT",
                    "Idempotency-Key was already used for a different request");
        }
        Payment existing =
                paymentRepository
                        .findById(record.paymentId())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found for idempotency record: "
                                                        + record.paymentId()));
        return toResult(existing);
    }

    private FraudResult checkFraud(CustomerProfile customer, Money billAmount, Instant now) {
        Instant startOfDay =
                LocalDate.ofInstant(now, ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        Money paidToday = paymentRepository.sumPaidOrInFlightSince(customer.id(), startOfDay);
        int recentCount =
                paymentRepository.countRecentPaymentsSince(
                        customer.id(), now.minus(fraudCheckService.velocityWindow()));

        return fraudCheckService.check(
                new FraudCheckRequest(
                        customer.id(),
                        billAmount,
                        customer.level(),
                        customer.blockedUntil(),
                        paidToday,
                        recentCount,
                        now));
    }

    private BillPaymentResponse invokeBillerPay(
            String paymentRef, ServiceInfo service, BillInquiry inquiry) {
        BillerGateway gateway = billerGatewayFactory.forBiller(inquiry.billerCode());
        try {
            return gateway.pay(
                    new BillPaymentRequest(
                            paymentRef, service.code(), inquiry.inputs(), inquiry.billAmount()));
        } catch (BillerUnavailableException ex) {
            return new BillPaymentResponse(
                    BillerOutcome.NO_ANSWER, null, "BILLER_UNAVAILABLE", ex.getMessage());
        }
    }

    private void applyBillerOutcome(
            Payment payment, BillPaymentResponse response, Instant occurredAt) {
        switch (response.outcome()) {
            case CONFIRMED -> {
                payment.confirm(response.billerReference(), occurredAt);
                walletService.capture(payment.holdId());
                if (payment.fee().isGreaterThan(Money.zero())) {
                    walletService.credit(
                            properties.feeIncomeWalletId(),
                            payment.fee(),
                            LedgerEntryType.FEE_INCOME,
                            payment.reference());
                }
                if (payment.agentId() != null
                        && !payment.commissionPaid()
                        && payment.fee().isGreaterThan(Money.zero())) {
                    Money commission = feeService.commissionFor(payment.fee());
                    if (commission.isGreaterThan(Money.zero())
                            && payment.recordAgentCommission(commission)) {
                        UUID agentWalletId = walletService.walletIdOf(payment.agentId());
                        walletService.credit(
                                agentWalletId,
                                commission,
                                LedgerEntryType.COMMISSION,
                                payment.reference());
                    }
                }
                paymentRepository.save(payment);
                retryTaskRepository.cancelPendingForPayment(payment.id(), occurredAt);
                eventPublisher.publishEvent(
                        new PaymentCompleted(
                                payment.reference(),
                                payment.id(),
                                payment.customerId(),
                                payment.agentId(),
                                payment.billerCode(),
                                payment.billAmount(),
                                payment.fee(),
                                payment.total(),
                                occurredAt));
            }
            case REFUSED -> {
                String reason =
                        formatReason(
                                response.errorCode(), response.message(), "Biller refused payment");
                payment.fail(reason, occurredAt);
                paymentRepository.save(payment);
                eventPublisher.publishEvent(
                        new PaymentFailed(
                                payment.reference(),
                                payment.id(),
                                payment.customerId(),
                                payment.agentId(),
                                payment.billerCode(),
                                payment.billAmount(),
                                payment.fee(),
                                payment.total(),
                                reason,
                                occurredAt));

                walletService.release(payment.holdId());
                payment.markRefunded("Hold released after biller refusal", occurredAt);
                paymentRepository.save(payment);
                retryTaskRepository.cancelPendingForPayment(payment.id(), occurredAt);
                eventPublisher.publishEvent(
                        new PaymentRefunded(
                                payment.reference(),
                                payment.id(),
                                payment.customerId(),
                                payment.agentId(),
                                payment.billerCode(),
                                payment.billAmount(),
                                payment.fee(),
                                payment.total(),
                                occurredAt));
            }
            case NO_ANSWER -> {
                if (payment.status() == PaymentStatus.UNKNOWN) {
                    log.info(
                            "Payment {} remains UNKNOWN after NO_ANSWER; funds stay held",
                            payment.reference());
                    return;
                }
                String reason =
                        formatReason(
                                response.errorCode(),
                                response.message(),
                                "No answer from biller within timeout");
                payment.markUnknown(reason, occurredAt);
                paymentRepository.save(payment);
                eventPublisher.publishEvent(
                        new PaymentUnknown(
                                payment.reference(),
                                payment.id(),
                                payment.customerId(),
                                payment.agentId(),
                                payment.billerCode(),
                                payment.billAmount(),
                                payment.fee(),
                                payment.total(),
                                reason,
                                occurredAt));
                retryTaskRepository.save(
                        RetryTask.scheduleFirst(
                                payment.id(),
                                payment.reference(),
                                payment.billerCode(),
                                properties.retryDelays(),
                                occurredAt));
            }
            case ACCEPTED_PENDING -> {
                // Async biller (TopUpNet): keep SENT_TO_BILLER and hold until callback arrives.
            }
        }
    }

    private static void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BusinessRuleException(
                    "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required");
        }
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BusinessRuleException(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be at most "
                            + MAX_IDEMPOTENCY_KEY_LENGTH
                            + " characters");
        }
    }

    private static String generateRef(String prefix, UUID id) {
        return prefix + "-" + id.toString().replace("-", "").toUpperCase();
    }

    private static String formatReason(String errorCode, String message, String fallback) {
        boolean hasCode = errorCode != null && !errorCode.isBlank();
        boolean hasMsg = message != null && !message.isBlank();
        if (hasCode && hasMsg) {
            return errorCode + ": " + message;
        }
        if (hasMsg) {
            return message;
        }
        if (hasCode) {
            return errorCode;
        }
        return fallback;
    }

    private static PaymentResult toResult(Payment payment) {
        return new PaymentResult(
                payment.reference(), payment.status(), payment.total(), payment.failureReason());
    }

    private static PaymentView toView(Payment payment) {
        return new PaymentView(
                payment.id(),
                payment.reference(),
                payment.customerId(),
                payment.agentId(),
                payment.serviceId(),
                payment.billerCode(),
                payment.billAmount(),
                payment.fee(),
                payment.total(),
                payment.status(),
                payment.createdAt(),
                payment.updatedAt());
    }
}
