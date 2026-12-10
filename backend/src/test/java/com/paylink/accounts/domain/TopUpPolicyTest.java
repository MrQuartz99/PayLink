package com.paylink.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * Graded TDD feature #2 (issue #31, FR-4): top-up amount range and blocked-account rules. Limits
 * are passed in from configuration by the caller, never literals in the policy.
 */
class TopUpPolicyTest {

    private static final Money MIN = Money.of("10.00");
    private static final Money MAX = Money.of("30000.00");
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    private final TopUpPolicy policy = new TopUpPolicy();

    @Test
    void amountAtMinimumIsAllowed() {
        assertThatCode(() -> policy.validate(MIN, MIN, MAX, null, NOW)).doesNotThrowAnyException();
    }

    @Test
    void amountAtMaximumIsAllowed() {
        assertThatCode(() -> policy.validate(MAX, MIN, MAX, null, NOW)).doesNotThrowAnyException();
    }

    @Test
    void amountBelowMinimumIsRejected() {
        assertOutOfRange(Money.of("9.99"));
    }

    @Test
    void amountAboveMaximumIsRejected() {
        assertOutOfRange(Money.of("30000.01"));
    }

    @Test
    void zeroAmountIsRejected() {
        assertOutOfRange(Money.zero());
    }

    @Test
    void negativeAmountIsRejected() {
        assertOutOfRange(Money.of("-5.00"));
    }

    @Test
    void blockedCustomerIsRejected() {
        assertThatThrownBy(
                        () ->
                                policy.validate(
                                        Money.of("100.00"), MIN, MAX, NOW.plusSeconds(60), NOW))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("ACCOUNT_BLOCKED"));
    }

    @Test
    void expiredBlockIsAllowed() {
        assertThatCode(
                        () ->
                                policy.validate(
                                        Money.of("100.00"), MIN, MAX, NOW.minusSeconds(60), NOW))
                .doesNotThrowAnyException();
    }

    private void assertOutOfRange(Money amount) {
        assertThatThrownBy(() -> policy.validate(amount, MIN, MAX, null, NOW))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("TOP_UP_OUT_OF_RANGE"));
    }
}
