package com.paylink.fraud.domain;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import java.util.Objects;

/**
 * Chain-of-Responsibility base class (plain Java, no framework annotations) for evaluating fraud
 * rules in order and short-circuiting on the first rejection.
 */
public abstract class FraudRule {

    private FraudRule next;

    public FraudRule linkWith(FraudRule next) {
        Objects.requireNonNull(next, "next rule must not be null");
        if (next == this) {
            throw new IllegalArgumentException("Fraud rule cannot link to itself");
        }
        this.next = next;
        return next;
    }

    public final FraudResult check(FraudCheckRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        FraudResult result = evaluate(request);
        if (!result.passed()) {
            return result;
        }
        return next != null ? next.check(request) : FraudResult.allow();
    }

    protected abstract FraudResult evaluate(FraudCheckRequest request);
}
