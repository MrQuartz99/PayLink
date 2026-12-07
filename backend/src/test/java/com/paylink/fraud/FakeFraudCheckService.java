package com.paylink.fraud;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link FraudCheckService};
 * the owner (Member D) keeps it in sync.
 */
public class FakeFraudCheckService implements FraudCheckService {

    private final AtomicReference<FraudResult> nextResult =
            new AtomicReference<>(FraudResult.allow());
    private final List<FraudCheckRequest> requests = new CopyOnWriteArrayList<>();

    public void rejectWith(String code, String reason) {
        nextResult.set(FraudResult.reject(code, reason));
    }

    public void allowAll() {
        nextResult.set(FraudResult.allow());
    }

    @Override
    public FraudResult check(FraudCheckRequest request) {
        requests.add(request);
        return nextResult.get();
    }

    public List<FraudCheckRequest> requests() {
        return List.copyOf(requests);
    }
}
