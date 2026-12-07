package com.paylink.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.util.Map;
import org.junit.jupiter.api.Test;

// TODO(Member C): extend BillerGatewayContract
class FakeBillerGatewayTest {

    @Test
    void scriptsConfirmRefusalTimeoutPendingAndInquiryUnavailable() {
        FakeBillerGatewayFactory factory = new FakeBillerGatewayFactory();
        FakeBillerGateway gateway = factory.gateway("ELECTROCO");

        gateway.inquiryAmount(Money.of("420.00"));
        assertThat(
                        gateway.inquire(
                                        new BillInquiryRequest(
                                                "INQ-1", "ELECTRICITY_BILL", Map.of()))
                                .amountDue())
                .isEqualTo(Money.of("420.00"));

        gateway.inquiryUnavailable();
        assertThatThrownBy(
                        () ->
                                gateway.inquire(
                                        new BillInquiryRequest(
                                                "INQ-2", "ELECTRICITY_BILL", Map.of())))
                .isInstanceOf(BillerUnavailableException.class);

        gateway.willRefuse("ERR_1", "bad meter").willTimeout().willAcceptPending();

        assertThat(
                        gateway.pay(
                                        new BillPaymentRequest(
                                                "P-1",
                                                "ELECTRICITY_BILL",
                                                Map.of(),
                                                Money.of("350.00")))
                                .outcome())
                .isEqualTo(BillerOutcome.REFUSED);
        assertThat(
                        gateway.pay(
                                        new BillPaymentRequest(
                                                "P-2",
                                                "ELECTRICITY_BILL",
                                                Map.of(),
                                                Money.of("350.00")))
                                .outcome())
                .isEqualTo(BillerOutcome.NO_ANSWER);
        assertThat(
                        gateway.pay(
                                        new BillPaymentRequest(
                                                "P-3",
                                                "ELECTRICITY_BILL",
                                                Map.of(),
                                                Money.of("350.00")))
                                .outcome())
                .isEqualTo(BillerOutcome.ACCEPTED_PENDING);
        assertThat(gateway.queryStatus("P-3").outcome()).isEqualTo(BillerOutcome.CONFIRMED);

        assertThatThrownBy(() -> factory.forBiller("UNKNOWN"))
                .isInstanceOf(NotFoundException.class);
    }
}
