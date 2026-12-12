package com.paylink.fraud;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.VerificationLevel;
import com.paylink.shared.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Shared contract test suite (Plan section 11) that both {@link FakeFraudCheckService} and the real
 * {@link com.paylink.fraud.application.FraudPolicyCheckService} must pass.
 */
public abstract class FraudCheckServiceContract {

    protected static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    protected abstract FraudCheckService fraudCheckService();

    @Test
    void allowsValidTransactionWithinLimits() {
        FraudResult result =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("350.00"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.of("1000.00"),
                                        2));

        assertThat(result.passed()).isTrue();
        assertThat(result.code()).isNull();
    }

    @Test
    void rejectsActiveBlockedAccountAndAllowsOnceBlockExpired() {
        FraudResult blocked =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("100.00"),
                                        VerificationLevel.BASIC,
                                        NOW.plusSeconds(300),
                                        Money.zero(),
                                        0));
        FraudResult expired =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("100.00"),
                                        VerificationLevel.BASIC,
                                        NOW,
                                        Money.zero(),
                                        0));

        assertThat(blocked.passed()).isFalse();
        assertThat(blocked.code()).isEqualTo("CUSTOMER_BLOCKED");
        assertThat(expired.passed()).isTrue();
    }

    @Test
    void rejectsAmountsOutsideSinglePaymentLimitsAndAcceptsBoundaries() {
        FraudResult belowMin =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("4.99"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.zero(),
                                        0));
        FraudResult exactMin =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("5.00"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.zero(),
                                        0));
        FraudResult exactMax =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("10000.00"),
                                        VerificationLevel.VERIFIED,
                                        null,
                                        Money.zero(),
                                        0));
        FraudResult aboveMax =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("10000.01"),
                                        VerificationLevel.VERIFIED,
                                        null,
                                        Money.zero(),
                                        0));

        assertThat(belowMin.passed()).isFalse();
        assertThat(belowMin.code()).isEqualTo("SINGLE_PAYMENT_LIMIT_EXCEEDED");
        assertThat(exactMin.passed()).isTrue();
        assertThat(exactMax.passed()).isTrue();
        assertThat(aboveMax.passed()).isFalse();
        assertThat(aboveMax.code()).isEqualTo("SINGLE_PAYMENT_LIMIT_EXCEEDED");
    }

    @Test
    void enforcesDailyLimitForBasicAndVerifiedTiers() {
        FraudResult basicAllowed =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("200.00"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.of("4800.00"),
                                        0));
        FraudResult basicRejected =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("200.01"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.of("4800.00"),
                                        0));
        FraudResult verifiedAllowed =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("5000.00"),
                                        VerificationLevel.VERIFIED,
                                        null,
                                        Money.of("25000.00"),
                                        0));
        FraudResult verifiedRejected =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("5000.01"),
                                        VerificationLevel.VERIFIED,
                                        null,
                                        Money.of("25000.00"),
                                        0));

        assertThat(basicAllowed.passed()).isTrue();
        assertThat(basicRejected.passed()).isFalse();
        assertThat(basicRejected.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat(verifiedAllowed.passed()).isTrue();
        assertThat(verifiedRejected.passed()).isFalse();
        assertThat(verifiedRejected.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
    }

    @Test
    void rejectsWhenVelocityMaxPaymentsReachedInWindow() {
        FraudResult fifthAllowed =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("100.00"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.zero(),
                                        4));
        FraudResult sixthRejected =
                fraudCheckService()
                        .check(
                                request(
                                        Money.of("100.00"),
                                        VerificationLevel.BASIC,
                                        null,
                                        Money.zero(),
                                        5));

        assertThat(fifthAllowed.passed()).isTrue();
        assertThat(sixthRejected.passed()).isFalse();
        assertThat(sixthRejected.code()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
        assertThat(sixthRejected.reason())
                .isEqualTo("velocity limit exceeded; account blocked for 10 minutes");
        assertThat(sixthRejected.blockFor()).isEqualTo(Duration.ofMinutes(10));
    }

    protected static FraudCheckRequest request(
            Money amount,
            VerificationLevel level,
            Instant blockedUntil,
            Money paidToday,
            int paymentsLastMinute) {
        return new FraudCheckRequest(
                UUID.randomUUID(), amount, level, blockedUntil, paidToday, paymentsLastMinute, NOW);
    }
}
