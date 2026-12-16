package com.paylink.payments.application;

import com.paylink.payments.domain.DailyTotalsCalculator;
import com.paylink.payments.domain.DailyTotalsCalculator.DailyTotals;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Application service computing FR-28 admin daily payment and financial totals. */
@Service
public class AdminDashboardService {

    private final PaymentRepository paymentRepository;
    private final Clock clock;

    public AdminDashboardService(PaymentRepository paymentRepository, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DailyTotals dailyTotals(LocalDate requestedDate) {
        LocalDate businessDate =
                requestedDate != null
                        ? requestedDate
                        : LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        Instant startInclusive = businessDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endExclusive = businessDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<Payment> payments = paymentRepository.findCreatedBetween(startInclusive, endExclusive);
        return DailyTotalsCalculator.summarize(businessDate, payments);
    }
}
