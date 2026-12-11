package com.paylink.fraud.domain;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import java.time.Instant;
import java.util.Objects;

/** Rejects payments from customers with an active block window ({@code blockedUntil > at}). */
public class BlockedAccountRule extends FraudRule {

    @Override
    protected FraudResult evaluate(FraudCheckRequest request) {
        Instant at = Objects.requireNonNull(request.at(), "at must not be null");
        Instant blockedUntil = request.blockedUntil();
        if (blockedUntil != null && blockedUntil.isAfter(at)) {
            return FraudResult.reject(
                    "CUSTOMER_BLOCKED", "Account is blocked until " + blockedUntil);
        }
        return FraudResult.allow();
    }
}
