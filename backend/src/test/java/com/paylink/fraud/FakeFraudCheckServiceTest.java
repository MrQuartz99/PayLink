package com.paylink.fraud;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.accounts.VerificationLevel;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member D): extend FraudCheckServiceContract
class FakeFraudCheckServiceTest {

    @Test
    void allowsByDefaultAndSupportsScriptedRejection() {
        FakeFraudCheckService fraud = new FakeFraudCheckService();
        FraudCheckRequest req =
                new FraudCheckRequest(
                        UUID.randomUUID(),
                        Money.of("100.00"),
                        VerificationLevel.BASIC,
                        null,
                        Money.zero(),
                        0,
                        Instant.now());

        assertThat(fraud.check(req).passed()).isTrue();

        fraud.rejectWith("DAILY_LIMIT_EXCEEDED", "Daily limit exceeded");
        FraudResult rejected = fraud.check(req);
        assertThat(rejected.passed()).isFalse();
        assertThat(rejected.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat(fraud.requests()).hasSize(2);
    }
}
