package com.paylink.payments.domain;

import com.paylink.payments.IllegalTransitionException;
import com.paylink.payments.PaymentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * State pattern contract for the 8 approved payment lifecycle states (Brief section 2.5). Every
 * transition throws {@link IllegalTransitionException} by default; concrete state classes override
 * only their permitted transitions.
 */
public sealed interface PaymentState
        permits InitiatedState,
                FundsHeldState,
                SentToBillerState,
                UnknownState,
                CompletedState,
                FailedState,
                RejectedState,
                RefundedState {

    PaymentStatus status();

    default boolean isFinal() {
        return false;
    }

    default void onFundsHeld(Payment payment, UUID holdId, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onRejected(Payment payment, String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onSentToBiller(Payment payment, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onConfirmed(Payment payment, String billerReference, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onFailed(Payment payment, String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onTimeout(Payment payment, String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    default void onRefunded(Payment payment, String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
