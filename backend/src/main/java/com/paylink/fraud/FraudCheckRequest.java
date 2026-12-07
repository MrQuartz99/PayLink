package com.paylink.fraud;

import com.paylink.accounts.VerificationLevel;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Input passed by {@code payments} to {@link FraudCheckService#check(FraudCheckRequest)}. */
public record FraudCheckRequest(
        UUID customerId,
        Money amount,
        VerificationLevel verificationLevel,
        Instant blockedUntil,
        Money paidToday,
        int paymentsLastMinute,
        Instant at) {}
