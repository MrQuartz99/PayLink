package com.paylink.fraud;

/** Result returned by the fraud rule chain. */
public record FraudResult(boolean passed, String code, String reason) {

    public static FraudResult allow() {
        return new FraudResult(true, null, null);
    }

    public static FraudResult reject(String code, String reason) {
        return new FraudResult(false, code, reason);
    }
}
