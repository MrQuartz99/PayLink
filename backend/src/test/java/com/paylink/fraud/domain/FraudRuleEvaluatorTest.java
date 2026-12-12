package com.paylink.fraud.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.VerificationLevel;
import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import com.paylink.shared.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FraudRuleEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    private static final FraudPolicy DEFAULT_POLICY =
            new FraudPolicy(
                    Money.of("5.00"),
                    Money.of("10000.00"),
                    Money.of("5000.00"),
                    Money.of("30000.00"),
                    60,
                    5,
                    10);

    @Test
    void allowsNormalTransactionWithinAllLimits() {
        FraudRule chain = DEFAULT_POLICY.buildRuleChain();
        FraudCheckRequest request =
                request(Money.of("350.00"), VerificationLevel.BASIC, null, Money.of("1000.00"), 2);

        FraudResult result = chain.check(request);

        assertThat(result.passed()).isTrue();
        assertThat(result.code()).isNull();
        assertThat(result.reason()).isNull();
    }

    @Test
    void rejectsActiveBlockedAccountAndAllowsOnceBlockExpires() {
        FraudRule rule = new BlockedAccountRule();

        FraudResult blockedResult =
                rule.check(
                        request(
                                Money.of("100.00"),
                                VerificationLevel.BASIC,
                                NOW.plusSeconds(300),
                                Money.zero(),
                                0));
        FraudResult expiredAtExactBoundary =
                rule.check(
                        request(Money.of("100.00"), VerificationLevel.BASIC, NOW, Money.zero(), 0));

        assertThat(blockedResult.passed()).isFalse();
        assertThat(blockedResult.code()).isEqualTo("CUSTOMER_BLOCKED");
        assertThat(expiredAtExactBoundary.passed()).isTrue();
    }

    @Test
    void enforcesSinglePaymentBoundsWithExactBoundaryValues() {
        FraudRule rule = new SinglePaymentLimitRule(Money.of("5.00"), Money.of("10000.00"));

        FraudResult belowMin =
                rule.check(
                        request(Money.of("4.99"), VerificationLevel.BASIC, null, Money.zero(), 0));
        FraudResult exactMin =
                rule.check(
                        request(Money.of("5.00"), VerificationLevel.BASIC, null, Money.zero(), 0));
        FraudResult exactMax =
                rule.check(
                        request(
                                Money.of("10000.00"),
                                VerificationLevel.VERIFIED,
                                null,
                                Money.zero(),
                                0));
        FraudResult aboveMax =
                rule.check(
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
    void enforcesCumulativeDailyLimitByVerificationTierAtExactBoundary() {
        FraudRule rule = new DailyLimitRule(Money.of("5000.00"), Money.of("30000.00"));

        FraudResult basicExactLimit =
                rule.check(
                        request(
                                Money.of("200.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.of("4800.00"),
                                0));
        FraudResult basicOverByOnePiaster =
                rule.check(
                        request(
                                Money.of("200.01"),
                                VerificationLevel.BASIC,
                                null,
                                Money.of("4800.00"),
                                0));
        FraudResult verifiedExactLimit =
                rule.check(
                        request(
                                Money.of("5000.00"),
                                VerificationLevel.VERIFIED,
                                null,
                                Money.of("25000.00"),
                                0));
        FraudResult verifiedOverByOnePiaster =
                rule.check(
                        request(
                                Money.of("5000.01"),
                                VerificationLevel.VERIFIED,
                                null,
                                Money.of("25000.00"),
                                0));

        assertThat(basicExactLimit.passed()).isTrue();
        assertThat(basicOverByOnePiaster.passed()).isFalse();
        assertThat(basicOverByOnePiaster.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat(verifiedExactLimit.passed()).isTrue();
        assertThat(verifiedOverByOnePiaster.passed()).isFalse();
        assertThat(verifiedOverByOnePiaster.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
    }

    @Test
    void enforcesVelocityLimitWhenMaxPaymentsReachedInWindow() {
        FraudRule rule = new VelocityRule(5, Duration.ofMinutes(10));

        FraudResult fifthPayment =
                rule.check(
                        request(
                                Money.of("100.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.zero(),
                                4));
        FraudResult sixthPayment =
                rule.check(
                        request(
                                Money.of("100.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.zero(),
                                5));
        FraudResult seventhPayment =
                rule.check(
                        request(
                                Money.of("100.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.zero(),
                                6));

        assertThat(fifthPayment.passed()).isTrue();
        assertThat(sixthPayment.passed()).isFalse();
        assertThat(sixthPayment.code()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
        assertThat(sixthPayment.reason())
                .isEqualTo("velocity limit exceeded; account blocked for 10 minutes");
        assertThat(sixthPayment.blockFor()).isEqualTo(Duration.ofMinutes(10));
        assertThat(fifthPayment.blockFor()).isNull();
        assertThat(seventhPayment.passed()).isFalse();
        assertThat(seventhPayment.code()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
    }

    @Test
    void ruleChainShortCircuitsInConfiguredPriorityOrder() {
        FraudRule chain = DEFAULT_POLICY.buildRuleChain();
        FraudCheckRequest blockedAndOverLimit =
                request(
                        Money.of("15000.00"),
                        VerificationLevel.BASIC,
                        NOW.plusSeconds(600),
                        Money.of("4900.00"),
                        5);

        FraudResult result = chain.check(blockedAndOverLimit);

        assertThat(result.passed()).isFalse();
        assertThat(result.code()).isEqualTo("CUSTOMER_BLOCKED");
    }

    private static FraudCheckRequest request(
            Money amount,
            VerificationLevel level,
            Instant blockedUntil,
            Money paidToday,
            int paymentsLastMinute) {
        return new FraudCheckRequest(
                UUID.randomUUID(), amount, level, blockedUntil, paidToday, paymentsLastMinute, NOW);
    }
}
