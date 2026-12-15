package com.paylink.payments.application;

import com.paylink.integration.BillerResultReceived;
import com.paylink.payments.PaymentService;
import com.paylink.shared.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listens for asynchronous {@link BillerResultReceived} events published by {@code integration}
 * (e.g. TopUpNet callbacks) and delegates to {@link PaymentService#onBillerResult} for exactly-once
 * settlement (FR-14).
 */
@Component
public class BillerResultEventListener {

    private static final Logger log = LoggerFactory.getLogger(BillerResultEventListener.class);

    private final PaymentService paymentService;

    public BillerResultEventListener(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @EventListener
    public void on(BillerResultReceived event) {
        String reason = formatReason(event.errorCode(), event.message());
        try {
            paymentService.onBillerResult(
                    event.paymentRef(), event.outcome(), event.billerReference(), reason);
        } catch (NotFoundException ex) {
            log.warn(
                    "Rejected BillerResultReceived for unknown paymentRef={} biller={} outcome={}",
                    event.paymentRef(),
                    event.billerCode(),
                    event.outcome());
            throw ex;
        }
    }

    private static String formatReason(String errorCode, String message) {
        boolean hasCode = errorCode != null && !errorCode.isBlank();
        boolean hasMsg = message != null && !message.isBlank();
        if (hasCode && hasMsg) {
            return errorCode + ": " + message;
        }
        if (hasMsg) {
            return message;
        }
        return hasCode ? errorCode : null;
    }
}
