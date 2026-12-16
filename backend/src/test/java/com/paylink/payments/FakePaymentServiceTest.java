package com.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.integration.BillerOutcome;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FakePaymentServiceTest extends PaymentServiceContract {

    private FakePaymentService payments;

    @BeforeEach
    void setUp() {
        payments = new FakePaymentService();
    }

    @Override
    protected PaymentService paymentService() {
        return payments;
    }

    @Override
    protected String seedSentToBillerPayment() {
        String ref = "PAY-FAKE-" + UUID.randomUUID().toString().substring(0, 8);
        payments.preset(
                new PaymentView(
                        UUID.randomUUID(),
                        ref,
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID(),
                        "TOPUPNET",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        PaymentStatus.SENT_TO_BILLER,
                        Instant.now(),
                        Instant.now()));
        return ref;
    }

    @Test
    void recordsBillerResultsAndRejectsUnsupportedOps() {
        String ref = seedSentToBillerPayment();
        payments.onBillerResult(ref, BillerOutcome.CONFIRMED, "ok");
        payments.onBillerResult(ref, BillerOutcome.REFUSED, "duplicate ignored");

        assertThat(payments.billerResults()).hasSize(2);
        assertThatThrownBy(
                        () ->
                                payments.inquire(
                                        new InquiryCommand(
                                                UUID.randomUUID(), UUID.randomUUID(), Map.of())))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(
                        () ->
                                payments.pay(
                                        new PayCommand(UUID.randomUUID(), UUID.randomUUID(), null),
                                        "key"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
