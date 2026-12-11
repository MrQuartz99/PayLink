package com.paylink.fraud;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.VerificationLevel;
import com.paylink.shared.Money;
import org.junit.jupiter.api.Test;

class FakeFraudCheckServiceTest extends FraudCheckServiceContract {

    private final FakeFraudCheckService fraud = new FakeFraudCheckService();

    @Override
    protected FraudCheckService fraudCheckService() {
        fraud.usePolicyRules();
        return fraud;
    }

    @Test
    void recordsRequestsAndSupportsScriptedOverrides() {
        FraudCheckRequest excessiveAmount =
                request(Money.of("25000.00"), VerificationLevel.BASIC, null, Money.zero(), 0);

        fraud.rejectWith("DAILY_LIMIT_EXCEEDED", "Daily limit exceeded");
        FraudResult rejected = fraud.check(excessiveAmount);
        assertThat(rejected.passed()).isFalse();
        assertThat(rejected.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");

        fraud.allowAll();
        assertThat(fraud.check(excessiveAmount).passed()).isTrue();
        assertThat(fraud.requests()).hasSize(2);
    }
}
