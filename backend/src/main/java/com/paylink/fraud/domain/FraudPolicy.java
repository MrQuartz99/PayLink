package com.paylink.fraud.domain;

import com.paylink.shared.Money;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/**
 * Plain-Java domain value object holding configured fraud limits and building the ordered {@link
 * FraudRule} evaluation chain.
 */
public record FraudPolicy(
        Money singlePaymentMin,
        Money singlePaymentMax,
        Money dailyLimitBasic,
        Money dailyLimitVerified,
        int velocityWindowSeconds,
        int velocityMaxPayments,
        int velocityBlockMinutes) {

    public static final String KEY_SINGLE_PAYMENT_MIN = "single_payment_min";
    public static final String KEY_SINGLE_PAYMENT_MAX = "single_payment_max";
    public static final String KEY_DAILY_LIMIT_BASIC = "daily_limit_basic";
    public static final String KEY_DAILY_LIMIT_VERIFIED = "daily_limit_verified";
    public static final String KEY_VELOCITY_WINDOW_SECONDS = "velocity_window_seconds";
    public static final String KEY_VELOCITY_MAX_PAYMENTS = "velocity_max_payments";
    public static final String KEY_VELOCITY_BLOCK_MINUTES = "velocity_block_minutes";

    public FraudPolicy {
        Objects.requireNonNull(singlePaymentMin, "singlePaymentMin must not be null");
        Objects.requireNonNull(singlePaymentMax, "singlePaymentMax must not be null");
        Objects.requireNonNull(dailyLimitBasic, "dailyLimitBasic must not be null");
        Objects.requireNonNull(dailyLimitVerified, "dailyLimitVerified must not be null");
        if (!singlePaymentMin.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("singlePaymentMin must be positive");
        }
        if (singlePaymentMax.isLessThan(singlePaymentMin)) {
            throw new IllegalArgumentException("singlePaymentMax must be >= singlePaymentMin");
        }
        if (!dailyLimitBasic.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("dailyLimitBasic must be positive");
        }
        if (dailyLimitVerified.isLessThan(dailyLimitBasic)) {
            throw new IllegalArgumentException("dailyLimitVerified must be >= dailyLimitBasic");
        }
        if (velocityWindowSeconds < 1) {
            throw new IllegalArgumentException("velocityWindowSeconds must be positive");
        }
        if (velocityMaxPayments < 1) {
            throw new IllegalArgumentException("velocityMaxPayments must be at least 1");
        }
        if (velocityBlockMinutes < 1) {
            throw new IllegalArgumentException("velocityBlockMinutes must be positive");
        }
    }

    /**
     * Resolves a {@link FraudPolicy} from persisted key/value settings, falling back per key to
     * {@code defaults} when absent or blank. Throws {@link IllegalArgumentException} (including
     * {@link NumberFormatException}) when a stored value is invalid.
     */
    public static FraudPolicy fromSettings(Map<String, String> settings, FraudPolicy defaults) {
        Objects.requireNonNull(defaults, "defaults must not be null");
        Map<String, String> safe = settings == null ? Map.of() : settings;
        return new FraudPolicy(
                moneyOrDefault(safe.get(KEY_SINGLE_PAYMENT_MIN), defaults.singlePaymentMin()),
                moneyOrDefault(safe.get(KEY_SINGLE_PAYMENT_MAX), defaults.singlePaymentMax()),
                moneyOrDefault(safe.get(KEY_DAILY_LIMIT_BASIC), defaults.dailyLimitBasic()),
                moneyOrDefault(safe.get(KEY_DAILY_LIMIT_VERIFIED), defaults.dailyLimitVerified()),
                intOrDefault(
                        safe.get(KEY_VELOCITY_WINDOW_SECONDS), defaults.velocityWindowSeconds()),
                intOrDefault(safe.get(KEY_VELOCITY_MAX_PAYMENTS), defaults.velocityMaxPayments()),
                intOrDefault(
                        safe.get(KEY_VELOCITY_BLOCK_MINUTES), defaults.velocityBlockMinutes()));
    }

    /**
     * Builds the fraud rule chain: BlockedAccount -> SinglePaymentLimit -> DailyLimit -> Velocity.
     */
    public FraudRule buildRuleChain() {
        FraudRule head = new BlockedAccountRule();
        head.linkWith(new SinglePaymentLimitRule(singlePaymentMin, singlePaymentMax))
                .linkWith(new DailyLimitRule(dailyLimitBasic, dailyLimitVerified))
                .linkWith(
                        new VelocityRule(
                                velocityMaxPayments, Duration.ofMinutes(velocityBlockMinutes)));
        return head;
    }

    private static Money moneyOrDefault(String raw, Money fallback) {
        return raw == null || raw.isBlank() ? fallback : Money.of(raw);
    }

    private static int intOrDefault(String raw, int fallback) {
        return raw == null || raw.isBlank() ? fallback : Integer.parseInt(raw.trim());
    }
}
