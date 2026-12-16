package com.paylink.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.payments.domain.DailyTotalsCalculator.DailyTotals;
import com.paylink.shared.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DailyTotalsCalculatorTest {

    private static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");

    @Test
    void aggregatesCountsFeesCommissionsFailuresAndBillerBreakdown() {
        UUID agentId = UUID.randomUUID();
        Payment p1 =
                Payment.initiate(
                        UUID.randomUUID(),
                        "PAY-1",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        agentId,
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "12345678901",
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        T0);
        p1.markFundsHeld(UUID.randomUUID(), T0.plusSeconds(1));
        p1.markSentToBiller(T0.plusSeconds(2));
        p1.confirm("ELC-1", T0.plusSeconds(3));
        p1.recordAgentCommission(Money.of("1.00"));

        Payment p2 =
                Payment.initiate(
                        UUID.randomUUID(),
                        "PAY-2",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID(),
                        "AQUACO",
                        "123456789",
                        Money.of("200.00"),
                        Money.of("2.50"),
                        Money.of("202.50"),
                        T0);
        p2.markFundsHeld(UUID.randomUUID(), T0.plusSeconds(1));
        p2.markSentToBiller(T0.plusSeconds(2));
        p2.fail("AQU_AMOUNT_EXCEEDS_BILL", T0.plusSeconds(3));
        p2.markRefunded("Hold released", T0.plusSeconds(4));

        Payment p3 =
                Payment.initiate(
                        UUID.randomUUID(),
                        "PAY-3",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "12345678901",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        T0);
        p3.reject("Daily limit exceeded", T0.plusSeconds(1));

        DailyTotals totals =
                DailyTotalsCalculator.summarize(LocalDate.of(2026, 12, 15), List.of(p1, p2, p3));

        assertThat(totals.paymentsToday()).isEqualTo(3);
        assertThat(totals.feesEarned()).isEqualTo(Money.of("2.50"));
        assertThat(totals.commissionsPaid()).isEqualTo(Money.of("1.00"));
        assertThat(totals.failuresToday()).isEqualTo(2);
        assertThat(totals.billerBreakdown()).hasSize(2);

        assertThat(totals.billerBreakdown().get(0).billerCode()).isEqualTo("AQUACO");
        assertThat(totals.billerBreakdown().get(0).totalCount()).isEqualTo(1);
        assertThat(totals.billerBreakdown().get(0).failedCount()).isEqualTo(1);
        assertThat(totals.billerBreakdown().get(0).volume()).isEqualTo(Money.zero());

        assertThat(totals.billerBreakdown().get(1).billerCode()).isEqualTo("ELECTROCO");
        assertThat(totals.billerBreakdown().get(1).totalCount()).isEqualTo(2);
        assertThat(totals.billerBreakdown().get(1).failedCount()).isEqualTo(1);
        assertThat(totals.billerBreakdown().get(1).volume()).isEqualTo(Money.of("352.50"));
    }
}
