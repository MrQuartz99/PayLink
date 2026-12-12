package com.paylink.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.payments.IllegalTransitionException;
import com.paylink.payments.PaymentStatus;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PaymentStateMachineTest {

    private static final Instant T0 = Instant.parse("2026-12-12T10:00:00Z");
    private static final Instant T1 = T0.plusSeconds(1);
    private static final Instant T2 = T0.plusSeconds(2);
    private static final Instant T3 = T0.plusSeconds(3);
    private static final Instant T4 = T0.plusSeconds(4);
    private static final Instant T5 = T0.plusSeconds(5);

    private static final UUID HOLD_ID = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");

    @Test
    void initiateStartsInInitiatedStateAndRecordsInitialEvent() {
        Payment payment = newPayment();

        assertThat(payment.status()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(payment.isFinal()).isFalse();
        assertThat(payment.events()).hasSize(1);

        PaymentEvent initial = payment.events().getFirst();
        assertThat(initial.paymentId()).isEqualTo(payment.id());
        assertThat(initial.fromStatus()).isNull();
        assertThat(initial.toStatus()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(initial.occurredAt()).isEqualTo(T0);
    }

    @Test
    void initiateRejectsInvalidAmounts() {
        assertThatThrownBy(
                        () ->
                                Payment.initiate(
                                        UUID.randomUUID(),
                                        "PAY-BAD-1",
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        null,
                                        UUID.randomUUID(),
                                        "ELECTROCO",
                                        "12345",
                                        Money.zero(),
                                        Money.of("2.50"),
                                        Money.of("2.50"),
                                        T0))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(
                        () ->
                                Payment.initiate(
                                        UUID.randomUUID(),
                                        "PAY-BAD-2",
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        null,
                                        UUID.randomUUID(),
                                        "ELECTROCO",
                                        "12345",
                                        Money.of("350.00"),
                                        Money.of("2.50"),
                                        Money.of("400.00"),
                                        T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void happyPathTransitionsThroughFundsHeldSentToBillerAndCompleted() {
        Payment payment = newPayment();

        payment.markFundsHeld(HOLD_ID, T1);
        assertThat(payment.status()).isEqualTo(PaymentStatus.FUNDS_HELD);
        assertThat(payment.holdId()).isEqualTo(HOLD_ID);
        assertThat(payment.isFinal()).isFalse();

        payment.markSentToBiller(T2);
        assertThat(payment.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
        assertThat(payment.isFinal()).isFalse();

        payment.confirm("ELC-998877", T3);
        assertThat(payment.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(payment.billerReference()).isEqualTo("ELC-998877");
        assertThat(payment.isFinal()).isTrue();
        assertThat(payment.updatedAt()).isEqualTo(T3);

        assertThat(payment.events())
                .extracting(PaymentEvent::fromStatus, PaymentEvent::toStatus)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(null, PaymentStatus.INITIATED),
                        org.assertj.core.groups.Tuple.tuple(
                                PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD),
                        org.assertj.core.groups.Tuple.tuple(
                                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER),
                        org.assertj.core.groups.Tuple.tuple(
                                PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED));
    }

    @Test
    void rejectionFromInitiatedIsFinalAndRecordsReason() {
        Payment payment = newPayment();

        payment.reject("Daily limit exceeded", T1);

        assertThat(payment.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(payment.failureReason()).isEqualTo("Daily limit exceeded");
        assertThat(payment.holdId()).isNull();
        assertThat(payment.isFinal()).isTrue();
        assertThat(payment.events()).hasSize(2);
        assertThat(payment.events().getLast().reason()).isEqualTo("Daily limit exceeded");
    }

    @Test
    void billerRefusalTransitionsFailedThenRefunded() {
        Payment payment = newPayment();
        payment.markFundsHeld(HOLD_ID, T1);
        payment.markSentToBiller(T2);

        payment.fail("AQU_AMOUNT_EXCEEDS_BILL", T3);
        assertThat(payment.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.failureReason()).isEqualTo("AQU_AMOUNT_EXCEEDS_BILL");
        assertThat(payment.isFinal()).isFalse();

        payment.markRefunded("Hold released to wallet", T4);
        assertThat(payment.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.isFinal()).isTrue();
        assertThat(payment.events()).hasSize(5);
    }

    @Test
    void timeoutBecomesUnknownAndCanLaterCompleteOrFailThenRefund() {
        Payment lateConfirm = newPayment();
        lateConfirm.markFundsHeld(HOLD_ID, T1);
        lateConfirm.markSentToBiller(T2);
        lateConfirm.markUnknown("Biller timed out after 10s", T3);

        assertThat(lateConfirm.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(lateConfirm.isFinal()).isFalse();

        lateConfirm.confirm("ELC-LATE-1", T4);
        assertThat(lateConfirm.status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(lateConfirm.billerReference()).isEqualTo("ELC-LATE-1");
        assertThat(lateConfirm.isFinal()).isTrue();
        assertThat(lateConfirm.events()).hasSize(5);

        Payment lateFail = newPayment();
        lateFail.markFundsHeld(HOLD_ID, T1);
        lateFail.markSentToBiller(T2);
        lateFail.markUnknown("Biller timed out after 10s", T3);
        lateFail.fail("Reconciliation confirmed not received", T4);
        lateFail.markRefunded("Hold released after reconciliation", T5);

        assertThat(lateFail.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(lateFail.isFinal()).isTrue();
        assertThat(lateFail.events()).hasSize(6);
    }

    @Test
    void unknownCanNeverTransitionDirectlyToRefunded() {
        Payment payment = paymentInState(PaymentStatus.UNKNOWN);
        int eventsBefore = payment.events().size();

        assertThatThrownBy(() -> payment.markRefunded("Attempted auto-refund", T4))
                .isInstanceOf(IllegalTransitionException.class)
                .hasFieldOrPropertyWithValue("code", "ILLEGAL_PAYMENT_TRANSITION")
                .hasFieldOrPropertyWithValue("fromStatus", PaymentStatus.UNKNOWN)
                .hasFieldOrPropertyWithValue("attemptedStatus", PaymentStatus.REFUNDED);

        assertThat(payment.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(payment.events()).hasSize(eventsBefore);
    }

    @ParameterizedTest
    @EnumSource(PaymentStatus.class)
    void finalStatesMatchBriefSection25(PaymentStatus status) {
        Payment payment = paymentInState(status);
        boolean expectedFinal =
                status == PaymentStatus.COMPLETED
                        || status == PaymentStatus.REJECTED
                        || status == PaymentStatus.REFUNDED;

        assertThat(payment.isFinal()).isEqualTo(expectedFinal);
    }

    @Test
    void allDisallowedTransitionsThrowAndLeavePaymentUnchanged() {
        Map<PaymentStatus, Set<PaymentStatus>> allowedTargets = new EnumMap<>(PaymentStatus.class);
        allowedTargets.put(
                PaymentStatus.INITIATED, Set.of(PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED));
        allowedTargets.put(PaymentStatus.FUNDS_HELD, Set.of(PaymentStatus.SENT_TO_BILLER));
        allowedTargets.put(
                PaymentStatus.SENT_TO_BILLER,
                Set.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.UNKNOWN));
        allowedTargets.put(
                PaymentStatus.UNKNOWN, Set.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED));
        allowedTargets.put(PaymentStatus.FAILED, Set.of(PaymentStatus.REFUNDED));
        allowedTargets.put(PaymentStatus.COMPLETED, Set.of());
        allowedTargets.put(PaymentStatus.REJECTED, Set.of());
        allowedTargets.put(PaymentStatus.REFUNDED, Set.of());

        Map<PaymentStatus, Consumer<Payment>> triggers = new EnumMap<>(PaymentStatus.class);
        triggers.put(PaymentStatus.FUNDS_HELD, p -> p.markFundsHeld(HOLD_ID, T5));
        triggers.put(PaymentStatus.REJECTED, p -> p.reject("rejected", T5));
        triggers.put(PaymentStatus.SENT_TO_BILLER, p -> p.markSentToBiller(T5));
        triggers.put(PaymentStatus.COMPLETED, p -> p.confirm("BILLER-REF", T5));
        triggers.put(PaymentStatus.FAILED, p -> p.fail("refused", T5));
        triggers.put(PaymentStatus.UNKNOWN, p -> p.markUnknown("timeout", T5));
        triggers.put(PaymentStatus.REFUNDED, p -> p.markRefunded("released", T5));

        for (PaymentStatus from : PaymentStatus.values()) {
            Set<PaymentStatus> allowed = allowedTargets.get(from);
            for (Map.Entry<PaymentStatus, Consumer<Payment>> entry : triggers.entrySet()) {
                PaymentStatus target = entry.getKey();
                if (allowed.contains(target)) {
                    continue;
                }
                Payment payment = paymentInState(from);
                int eventsBefore = payment.events().size();

                assertThatThrownBy(() -> entry.getValue().accept(payment))
                        .as("Transition %s -> %s must be illegal", from, target)
                        .isInstanceOf(IllegalTransitionException.class)
                        .hasFieldOrPropertyWithValue("fromStatus", from)
                        .hasFieldOrPropertyWithValue("attemptedStatus", target);

                assertThat(payment.status()).isEqualTo(from);
                assertThat(payment.events()).hasSize(eventsBefore);
            }
        }
    }

    private static Payment newPayment() {
        return Payment.initiate(
                UUID.randomUUID(),
                "PAY-TEST-001",
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                UUID.randomUUID(),
                "ELECTROCO",
                "1234567890",
                Money.of("350.00"),
                Money.of("2.50"),
                Money.of("352.50"),
                T0);
    }

    private static Payment paymentInState(PaymentStatus target) {
        Payment payment = newPayment();
        switch (target) {
            case INITIATED -> {
                return payment;
            }
            case REJECTED -> {
                payment.reject("Fraud check failed", T1);
                return payment;
            }
            case FUNDS_HELD -> {
                payment.markFundsHeld(HOLD_ID, T1);
                return payment;
            }
            case SENT_TO_BILLER -> {
                payment.markFundsHeld(HOLD_ID, T1);
                payment.markSentToBiller(T2);
                return payment;
            }
            case UNKNOWN -> {
                payment.markFundsHeld(HOLD_ID, T1);
                payment.markSentToBiller(T2);
                payment.markUnknown("Timeout", T3);
                return payment;
            }
            case COMPLETED -> {
                payment.markFundsHeld(HOLD_ID, T1);
                payment.markSentToBiller(T2);
                payment.confirm("ELC-1", T3);
                return payment;
            }
            case FAILED -> {
                payment.markFundsHeld(HOLD_ID, T1);
                payment.markSentToBiller(T2);
                payment.fail("Refused", T3);
                return payment;
            }
            case REFUNDED -> {
                payment.markFundsHeld(HOLD_ID, T1);
                payment.markSentToBiller(T2);
                payment.fail("Refused", T3);
                payment.markRefunded("Released", T4);
                return payment;
            }
        }
        throw new AssertionError("Unhandled status: " + target);
    }
}
