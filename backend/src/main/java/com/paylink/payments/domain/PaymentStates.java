package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Stateless singleton registry mapping each {@link PaymentStatus} to its {@link PaymentState}. */
final class PaymentStates {

    private static final Map<PaymentStatus, PaymentState> BY_STATUS = buildRegistry();

    private PaymentStates() {}

    static PaymentState forStatus(PaymentStatus status) {
        Objects.requireNonNull(status, "status must not be null");
        PaymentState state = BY_STATUS.get(status);
        if (state == null) {
            throw new IllegalStateException("No PaymentState registered for status: " + status);
        }
        return state;
    }

    private static Map<PaymentStatus, PaymentState> buildRegistry() {
        EnumMap<PaymentStatus, PaymentState> map = new EnumMap<>(PaymentStatus.class);
        register(map, new InitiatedState());
        register(map, new FundsHeldState());
        register(map, new SentToBillerState());
        register(map, new UnknownState());
        register(map, new CompletedState());
        register(map, new FailedState());
        register(map, new RejectedState());
        register(map, new RefundedState());
        return map;
    }

    private static void register(Map<PaymentStatus, PaymentState> map, PaymentState state) {
        map.put(state.status(), state);
    }
}
