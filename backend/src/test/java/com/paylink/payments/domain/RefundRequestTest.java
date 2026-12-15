package com.paylink.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.payments.PaymentStatus;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefundRequestTest {

    private static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private static final UUID SUPPORT_ID = UUID.randomUUID();

    @Test
    void createsPendingRefundRequestOnlyForCompletedPayment() {
        Payment completed = completedPayment();
        RefundRequest req =
                RefundRequest.createForCompletedPayment(
                        completed, CUSTOMER_ID, "Double payment to utility", T0);

        assertThat(req.status()).isEqualTo(RefundStatus.PENDING);
        assertThat(req.paymentId()).isEqualTo(completed.id());
        assertThat(req.requestReason()).isEqualTo("Double payment to utility");
        assertThat(completed.status()).isEqualTo(PaymentStatus.COMPLETED);

        Payment notCompleted =
                Payment.initiate(
                        UUID.randomUUID(),
                        "PAY-INIT",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "12345678901",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        T0);

        assertThatThrownBy(
                        () ->
                                RefundRequest.createForCompletedPayment(
                                        notCompleted, CUSTOMER_ID, "Cancel", T0))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "PAYMENT_NOT_COMPLETED");
    }

    @Test
    void approveIsIdempotentAndBlocksSubsequentDecline() {
        RefundRequest req =
                RefundRequest.createForCompletedPayment(
                        completedPayment(), CUSTOMER_ID, "Wrong meter", T0);

        assertThat(req.approve(SUPPORT_ID, "Verified with biller", T0.plusSeconds(10))).isTrue();
        assertThat(req.status()).isEqualTo(RefundStatus.APPROVED);
        assertThat(req.reviewedBy()).isEqualTo(SUPPORT_ID);
        assertThat(req.decisionReason()).isEqualTo("Verified with biller");

        // Second approval is an idempotent no-op (returns false so wallet is never credited twice).
        assertThat(req.approve(SUPPORT_ID, "Retry click", T0.plusSeconds(20))).isFalse();

        assertThatThrownBy(() -> req.decline(SUPPORT_ID, "Changed mind", T0.plusSeconds(30)))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "REFUND_ALREADY_DECIDED");
    }

    @Test
    void declineIsIdempotentAndBlocksSubsequentApprove() {
        RefundRequest req =
                RefundRequest.createForCompletedPayment(
                        completedPayment(), CUSTOMER_ID, "Want refund", T0);

        assertThat(req.decline(SUPPORT_ID, "Service already consumed", T0.plusSeconds(10)))
                .isTrue();
        assertThat(req.status()).isEqualTo(RefundStatus.DECLINED);
        assertThat(req.decline(SUPPORT_ID, "Retry click", T0.plusSeconds(20))).isFalse();

        assertThatThrownBy(() -> req.approve(SUPPORT_ID, "Override", T0.plusSeconds(30)))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "REFUND_ALREADY_DECIDED");
    }

    private static Payment completedPayment() {
        Payment p =
                Payment.initiate(
                        UUID.randomUUID(),
                        "PAY-COMP-1",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "12345678901",
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        T0);
        p.markFundsHeld(UUID.randomUUID(), T0.plusSeconds(1));
        p.markSentToBiller(T0.plusSeconds(2));
        p.confirm("ELC-1", T0.plusSeconds(3));
        return p;
    }
}
