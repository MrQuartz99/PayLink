package com.paylink.fraud;

import java.time.Duration;

/** Public API of the {@code fraud} module. */
public interface FraudCheckService {

    FraudResult check(FraudCheckRequest request);

    /** Returns the active velocity lookback window configured in the fraud policy (FR-19). */
    Duration velocityWindow();
}
