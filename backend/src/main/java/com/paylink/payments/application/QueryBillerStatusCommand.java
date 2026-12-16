package com.paylink.payments.application;

import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerGatewayFactory;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.payments.domain.PaymentCommand;
import com.paylink.payments.domain.RetryTask;
import java.util.Objects;

/**
 * Concrete {@link PaymentCommand} (Command pattern) that queries a biller for the status of an
 * {@code UNKNOWN} payment (FR-13).
 */
public final class QueryBillerStatusCommand implements PaymentCommand {

    private final RetryTask task;
    private final BillerGatewayFactory gatewayFactory;

    public QueryBillerStatusCommand(RetryTask task, BillerGatewayFactory gatewayFactory) {
        this.task = Objects.requireNonNull(task, "task must not be null");
        this.gatewayFactory =
                Objects.requireNonNull(gatewayFactory, "gatewayFactory must not be null");
    }

    @Override
    public BillPaymentResponse execute() {
        BillerGateway gateway = gatewayFactory.forBiller(task.billerCode());
        try {
            return gateway.queryStatus(task.paymentRef());
        } catch (BillerUnavailableException ex) {
            return new BillPaymentResponse(
                    BillerOutcome.NO_ANSWER, null, "BILLER_UNAVAILABLE", ex.getMessage());
        }
    }

    public RetryTask task() {
        return task;
    }
}
