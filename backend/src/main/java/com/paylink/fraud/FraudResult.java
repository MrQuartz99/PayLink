package com.paylink.fraud;

import java.time.Duration;

/**
 * Result returned by the fraud rule chain. {@code blockFor} is set only when the rejection also
 * requires the customer to be blocked (FR-19 velocity limit); the caller applies the block.
 */
public record FraudResult(boolean passed, String code, String reason, Duration blockFor) {

    public static FraudResult allow() {
        return new FraudResult(true, null, null, null);
    }

    public static FraudResult reject(String code, String reason) {
        return new FraudResult(false, code, reason, null);
    }

    public static FraudResult rejectAndBlock(String code, String reason, Duration blockFor) {
        return new FraudResult(false, code, reason, blockFor);
    }
}
