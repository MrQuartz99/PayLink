package com.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.integration.BillerOutcome;
import org.junit.jupiter.api.Test;

/**
 * Shared contract test (Phase 2 Plan section 11) that both {@link FakePaymentService} and the real
 * {@link com.paylink.payments.application.PaymentOrchestrator} must pass so the fake stays honest.
 */
public abstract class PaymentServiceContract {

    protected abstract PaymentService paymentService();

    /** Seeds a payment currently in {@link PaymentStatus#SENT_TO_BILLER} and returns its ref. */
    protected abstract String seedSentToBillerPayment();

    @Test
    void findByReferenceReturnsEmptyForUnknownReference() {
        assertThat(paymentService().findByReference("PAY-DOES-NOT-EXIST")).isEmpty();
    }

    @Test
    void onBillerResultAppliesConfirmationExactlyOnceAndIgnoresDuplicates() {
        String ref = seedSentToBillerPayment();

        paymentService().onBillerResult(ref, BillerOutcome.CONFIRMED, "ELC-1", "Confirmed");
        paymentService().onBillerResult(ref, BillerOutcome.REFUSED, "ELC-1", "Duplicate refused");

        assertThat(paymentService().findByReference(ref))
                .get()
                .extracting(PaymentView::status)
                .isEqualTo(PaymentStatus.COMPLETED);
    }

    @Test
    void onBillerResultRefusalEndsInRefundedAndIgnoresLaterConfirmation() {
        String ref = seedSentToBillerPayment();

        paymentService().onBillerResult(ref, BillerOutcome.REFUSED, null, "Biller refused");
        paymentService().onBillerResult(ref, BillerOutcome.CONFIRMED, "LATE-OK", "Late duplicate");

        assertThat(paymentService().findByReference(ref))
                .get()
                .extracting(PaymentView::status)
                .isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    void onBillerResultNoAnswerMovesToUnknownAndCanLaterConfirm() {
        String ref = seedSentToBillerPayment();

        paymentService().onBillerResult(ref, BillerOutcome.NO_ANSWER, null, "Timeout");
        assertThat(paymentService().findByReference(ref))
                .get()
                .extracting(PaymentView::status)
                .isEqualTo(PaymentStatus.UNKNOWN);

        paymentService()
                .onBillerResult(ref, BillerOutcome.CONFIRMED, "LATE-REF", "Confirmed later");
        assertThat(paymentService().findByReference(ref))
                .get()
                .extracting(PaymentView::status)
                .isEqualTo(PaymentStatus.COMPLETED);
    }
}
