package com.paylink.fraud;

import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.shared.Money;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory fake: mirrors the real behaviour of {@link FraudCheckService} using the
 * seeded limits from V64 by default, while still supporting scripted {@link #rejectWith} and {@link
 * #allowAll} overrides for consumer tests; the owner (Member D) keeps it in sync.
 */
public class FakeFraudCheckService implements FraudCheckService {

    private final FraudPolicy defaultPolicy;
    private final AtomicReference<FraudResult> overrideResult = new AtomicReference<>(null);
    private final List<FraudCheckRequest> requests = new CopyOnWriteArrayList<>();

    public FakeFraudCheckService() {
        this(
                new FraudPolicy(
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        Money.of("5000.00"),
                        Money.of("30000.00"),
                        60,
                        5,
                        10));
    }

    public FakeFraudCheckService(FraudPolicy defaultPolicy) {
        this.defaultPolicy =
                Objects.requireNonNull(defaultPolicy, "defaultPolicy must not be null");
    }

    public void rejectWith(String code, String reason) {
        overrideResult.set(FraudResult.reject(code, reason));
    }

    public void allowAll() {
        overrideResult.set(FraudResult.allow());
    }

    public void usePolicyRules() {
        overrideResult.set(null);
    }

    @Override
    public FraudResult check(FraudCheckRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        requests.add(request);
        FraudResult override = overrideResult.get();
        if (override != null) {
            return override;
        }
        return defaultPolicy.buildRuleChain().check(request);
    }

    @Override
    public Duration velocityWindow() {
        return Duration.ofSeconds(defaultPolicy.velocityWindowSeconds());
    }

    public List<FraudCheckRequest> requests() {
        return List.copyOf(requests);
    }
}
