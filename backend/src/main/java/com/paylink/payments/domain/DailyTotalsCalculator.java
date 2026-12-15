package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import com.paylink.shared.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Pure domain calculator aggregating daily payment and financial totals for FR-28. */
public final class DailyTotalsCalculator {

    public record BillerTotals(
            String billerCode, long totalCount, long failedCount, Money volume) {}

    public record DailyTotals(
            LocalDate date,
            long paymentsToday,
            Money feesEarned,
            Money commissionsPaid,
            long failuresToday,
            List<BillerTotals> billerBreakdown) {}

    private DailyTotalsCalculator() {}

    public static DailyTotals summarize(LocalDate date, List<Payment> payments) {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(payments, "payments must not be null");

        long totalCount = payments.size();
        Money feesEarned = Money.zero();
        Money commissionsPaid = Money.zero();
        long failuresToday = 0;

        Map<String, BillerAccumulator> byBiller = new TreeMap<>();
        for (Payment payment : payments) {
            BillerAccumulator acc =
                    byBiller.computeIfAbsent(payment.billerCode(), BillerAccumulator::new);
            acc.totalCount++;

            if (payment.status() == PaymentStatus.COMPLETED) {
                feesEarned = feesEarned.add(payment.fee());
                acc.volume = acc.volume.add(payment.total());
            }
            if (payment.commissionPaid()) {
                commissionsPaid = commissionsPaid.add(payment.agentCommission());
            }
            if (isFailure(payment.status())) {
                failuresToday++;
                acc.failedCount++;
            }
        }

        List<BillerTotals> breakdown = new ArrayList<>(byBiller.size());
        for (BillerAccumulator acc : byBiller.values()) {
            breakdown.add(
                    new BillerTotals(acc.billerCode, acc.totalCount, acc.failedCount, acc.volume));
        }

        return new DailyTotals(
                date,
                totalCount,
                feesEarned,
                commissionsPaid,
                failuresToday,
                List.copyOf(breakdown));
    }

    private static boolean isFailure(PaymentStatus status) {
        return status == PaymentStatus.FAILED
                || status == PaymentStatus.REJECTED
                || status == PaymentStatus.REFUNDED;
    }

    private static final class BillerAccumulator {
        final String billerCode;
        long totalCount = 0;
        long failedCount = 0;
        Money volume = Money.zero();

        BillerAccumulator(String billerCode) {
            this.billerCode = billerCode;
        }
    }
}
