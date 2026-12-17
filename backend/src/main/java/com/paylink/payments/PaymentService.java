package com.paylink.payments;

import com.paylink.integration.BillerOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Public API of the {@code payments} module. */
public interface PaymentService {

    BillInquiryView inquire(InquiryCommand cmd);

    PaymentResult pay(PayCommand cmd, String idempotencyKey);

    void onBillerResult(
            String paymentRef, BillerOutcome outcome, String billerReference, String reason);

    default void onBillerResult(String paymentRef, BillerOutcome outcome, String reason) {
        onBillerResult(paymentRef, outcome, null, reason);
    }

    Optional<PaymentView> findByReference(String paymentRef);

    List<PaymentView> findCreatedBetween(Instant startInclusive, Instant endExclusive);
}
