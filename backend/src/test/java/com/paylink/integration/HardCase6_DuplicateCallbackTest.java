package com.paylink.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.payments.FakePaymentService;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentView;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HardCase6_DuplicateCallbackTest {

    @Test
    void aDuplicateTopUpNetResultDoesNotApplyASecondPaymentTransition() {
        FakePaymentService payments = new FakePaymentService();
        payments.preset(
                new PaymentView(
                        UUID.randomUUID(),
                        "PAY-HC6-1",
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID(),
                        "TOPUPNET",
                        Money.of("50.00"),
                        Money.of("1.00"),
                        Money.of("51.00"),
                        PaymentStatus.SENT_TO_BILLER,
                        Instant.now(),
                        Instant.now()));

        payments.onBillerResult("PAY-HC6-1", BillerOutcome.CONFIRMED, "TopUpNet success callback");
        // TopUpNet redelivers the same result. It is logged, but the payment transition is applied
        // once.
        payments.onBillerResult("PAY-HC6-1", BillerOutcome.CONFIRMED, "Duplicate callback");

        assertEquals(
                PaymentStatus.COMPLETED,
                payments.findByReference("PAY-HC6-1").orElseThrow().status());
        assertEquals(2, payments.billerResults().size());
    }
}
