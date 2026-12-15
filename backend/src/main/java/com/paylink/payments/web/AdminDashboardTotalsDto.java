package com.paylink.payments.web;

import com.paylink.payments.domain.DailyTotalsCalculator.BillerTotals;
import com.paylink.payments.domain.DailyTotalsCalculator.DailyTotals;
import com.paylink.shared.Money;
import java.time.LocalDate;
import java.util.List;

/** Response DTO for {@code GET /api/v1/admin/dashboard} matching frontend types (FR-28). */
public record AdminDashboardTotalsDto(
        LocalDate date,
        long paymentsToday,
        Money feesEarned,
        Money commissionsPaid,
        long failuresToday,
        List<BillerBreakdownDto> billerBreakdown) {

    public record BillerBreakdownDto(
            String billerCode, long totalCount, long failedCount, Money volume) {

        public static BillerBreakdownDto from(BillerTotals totals) {
            return new BillerBreakdownDto(
                    totals.billerCode(),
                    totals.totalCount(),
                    totals.failedCount(),
                    totals.volume());
        }
    }

    public static AdminDashboardTotalsDto from(DailyTotals totals) {
        return new AdminDashboardTotalsDto(
                totals.date(),
                totals.paymentsToday(),
                totals.feesEarned(),
                totals.commissionsPaid(),
                totals.failuresToday(),
                totals.billerBreakdown().stream().map(BillerBreakdownDto::from).toList());
    }
}
