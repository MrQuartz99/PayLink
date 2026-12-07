package com.paylink.fraud;

/** Public API of the {@code fraud} module. */
public interface FraudCheckService {

    FraudResult check(FraudCheckRequest request);
}
