package com.paylink.payments.application;

import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGatewayFactory;
import com.paylink.integration.BillerOutcome;
import com.paylink.payments.PaymentService;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Scheduled worker that executes due {@link RetryTask} commands against billers for {@code UNKNOWN}
 * payments at the configured intervals (default 1, 5, 15 minutes — FR-13).
 */
@Component
public class RetryTaskWorker {

    private static final Logger log = LoggerFactory.getLogger(RetryTaskWorker.class);

    private final RetryTaskRepository retryTaskRepository;
    private final PaymentRepository paymentRepository;
    private final BillerGatewayFactory gatewayFactory;
    private final PaymentService paymentService;
    private final PaymentsProperties properties;
    private final TransactionOperations transactionOperations;
    private final Clock clock;

    public RetryTaskWorker(
            RetryTaskRepository retryTaskRepository,
            PaymentRepository paymentRepository,
            BillerGatewayFactory gatewayFactory,
            PaymentService paymentService,
            PaymentsProperties properties,
            TransactionOperations transactionOperations,
            Clock clock) {
        this.retryTaskRepository = retryTaskRepository;
        this.paymentRepository = paymentRepository;
        this.gatewayFactory = gatewayFactory;
        this.paymentService = paymentService;
        this.properties = properties;
        this.transactionOperations = transactionOperations;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${paylink.payments.retry-poll-interval:PT30S}")
    public void pollDueRetries() {
        processDueTasks();
    }

    /**
     * Processes all currently due {@code PENDING} retry tasks and returns how many were handled.
     */
    public int processDueTasks() {
        Instant now = clock.instant();
        List<RetryTask> dueTasks =
                transactionOperations.execute(status -> retryTaskRepository.findDuePending(now));
        if (dueTasks == null || dueTasks.isEmpty()) {
            return 0;
        }
        int processed = 0;
        for (RetryTask task : dueTasks) {
            processOne(task);
            processed++;
        }
        return processed;
    }

    private void processOne(RetryTask task) {
        Boolean stillUnknown =
                transactionOperations.execute(
                        status -> {
                            Optional<Payment> maybePayment =
                                    paymentRepository.findById(task.paymentId());
                            if (maybePayment.isEmpty()
                                    || maybePayment.get().status() != PaymentStatus.UNKNOWN) {
                                task.markCancelled(clock.instant());
                                retryTaskRepository.save(task);
                                return false;
                            }
                            return true;
                        });
        if (!Boolean.TRUE.equals(stillUnknown)) {
            return;
        }

        // Execute biller query outside any DB transaction so locks are never held over HTTP.
        QueryBillerStatusCommand command = new QueryBillerStatusCommand(task, gatewayFactory);
        BillPaymentResponse response = command.execute();

        transactionOperations.executeWithoutResult(
                status -> handleResponse(task, response, clock.instant()));
    }

    private void handleResponse(RetryTask task, BillPaymentResponse response, Instant now) {
        BillerOutcome outcome = response.outcome();
        if (outcome == BillerOutcome.CONFIRMED || outcome == BillerOutcome.REFUSED) {
            String reason = buildReason(response);
            paymentService.onBillerResult(
                    task.paymentRef(), outcome, response.billerReference(), reason);
            task.markDone(now);
            retryTaskRepository.save(task);
            return;
        }

        Optional<RetryTask> nextTask = task.advanceAfterNoAnswer(properties.retryDelays(), now);
        retryTaskRepository.save(task);
        if (nextTask.isPresent()) {
            retryTaskRepository.save(nextTask.get());
            log.info(
                    "Retry attempt {} for payment {} got {}; scheduled attempt {} at {}",
                    task.attempt(),
                    task.paymentRef(),
                    outcome,
                    nextTask.get().attempt(),
                    nextTask.get().runAt());
        } else {
            log.warn(
                    "All {} retry attempts exhausted for UNKNOWN payment {}; funds stay held for"
                            + " nightly reconciliation",
                    task.attempt(),
                    task.paymentRef());
        }
    }

    private static String buildReason(BillPaymentResponse response) {
        boolean hasCode = response.errorCode() != null && !response.errorCode().isBlank();
        boolean hasMsg = response.message() != null && !response.message().isBlank();
        if (hasCode && hasMsg) {
            return response.errorCode() + ": " + response.message();
        }
        if (hasMsg) {
            return response.message();
        }
        return hasCode ? response.errorCode() : null;
    }
}
