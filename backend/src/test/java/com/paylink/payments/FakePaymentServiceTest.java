package com.paylink.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.integration.BillerOutcome;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member B): extend PaymentServiceContract
class FakePaymentServiceTest {

    @Test
    void appliesBillerResultExactlyOnceAndRejectsUnsupportedOps() {
        FakePaymentService payments = new FakePaymentService();
        PaymentView preset =
                new PaymentView(
                        UUID.randomUUID(),
                        "PAY-100",
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID(),
                        "TOPUPNET",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        PaymentStatus.SENT_TO_BILLER,
                        Instant.now(),
                        Instant.now());
        payments.preset(preset);

        payments.onBillerResult("PAY-100", BillerOutcome.CONFIRMED, "ok");
        payments.onBillerResult("PAY-100", BillerOutcome.REFUSED, "duplicate ignored");

        assertThat(payments.findByReference("PAY-100"))
                .get()
                .extracting(PaymentView::status)
                .isEqualTo(PaymentStatus.COMPLETED);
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
