package com.paylink.fraud.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.accounts.VerificationLevel;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import com.paylink.fraud.InMemoryFraudSettingRepository;
import com.paylink.fraud.application.FraudAdminService.LimitsCommand;
import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FR-24 fraud admin tests: validation, audit and immediate runtime effect for checks. */
class FraudAdminServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private InMemoryFraudSettingRepository repository;
    private List<Object> events;
    private FraudAdminService admin;
    private FraudPolicyCheckService checkService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryFraudSettingRepository();
        FraudProperties properties =
                new FraudProperties(
                        new BigDecimal("5.00"),
                        new BigDecimal("10000.00"),
                        new BigDecimal("5000.00"),
                        new BigDecimal("30000.00"),
                        Duration.ofSeconds(60),
                        5,
                        Duration.ofMinutes(10));
        events = new ArrayList<>();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        admin = new FraudAdminService(repository, properties, events::add, clock);
        checkService = new FraudPolicyCheckService(repository, properties);
    }

    @Test
    void getLimitsReturnsDefaultsThenUpdatedLimits() {
        FraudPolicy defaults = admin.getLimits();
        assertThat(defaults.singlePaymentMin()).isEqualTo(Money.of("5.00"));
        assertThat(defaults.singlePaymentMax()).isEqualTo(Money.of("10000.00"));
        assertThat(defaults.dailyLimitBasic()).isEqualTo(Money.of("5000.00"));
        assertThat(defaults.dailyLimitVerified()).isEqualTo(Money.of("30000.00"));
        assertThat(defaults.velocityWindowSeconds()).isEqualTo(60);
        assertThat(defaults.velocityMaxPayments()).isEqualTo(5);
        assertThat(defaults.velocityBlockMinutes()).isEqualTo(10);

        FraudPolicy updated =
                admin.updateLimits(validCommand("Regulatory update"), "admin", "ADMIN");

        assertThat(updated.dailyLimitBasic()).isEqualTo(Money.of("1000.00"));
        assertThat(admin.getLimits().dailyLimitBasic()).isEqualTo(Money.of("1000.00"));
        assertThat(repository.lastUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void updateLimitsTakesEffectImmediatelyForSubsequentFraudChecksAndAudits() {
        FraudResult allowedBefore =
                checkService.check(
                        new FraudCheckRequest(
                                UUID.randomUUID(),
                                Money.of("600.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.of("500.00"),
                                0,
                                NOW));
        assertThat(allowedBefore.passed()).isTrue();

        admin.updateLimits(validCommand("Regulatory daily limit update"), "admin", "ADMIN");

        FraudResult dailyRejected =
                checkService.check(
                        new FraudCheckRequest(
                                UUID.randomUUID(),
                                Money.of("600.00"),
                                VerificationLevel.BASIC,
                                null,
                                Money.of("500.00"),
                                0,
                                NOW));
        assertThat(dailyRejected.passed()).isFalse();
        assertThat(dailyRejected.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");

        FraudResult velocityRejected =
                checkService.check(
                        new FraudCheckRequest(
                                UUID.randomUUID(),
                                Money.of("100.00"),
                                VerificationLevel.VERIFIED,
                                null,
                                Money.zero(),
                                2,
                                NOW));
        assertThat(velocityRejected.passed()).isFalse();
        assertThat(velocityRejected.code()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");

        assertThat(checkService.velocityWindow()).isEqualTo(Duration.ofSeconds(30));
        assertThat(events).hasSize(1);
        AdminActionPerformed event = (AdminActionPerformed) events.get(0);
        assertThat(event.actor()).isEqualTo("admin");
        assertThat(event.actorRole()).isEqualTo("ADMIN");
        assertThat(event.action()).isEqualTo("LIMITS_UPDATED");
        assertThat(event.entityType()).isEqualTo("FRAUD_SETTING");
        assertThat(event.reason()).isEqualTo("Regulatory daily limit update");
        assertThat(event.occurredAt()).isEqualTo(NOW);
    }

    @Test
    void invalidLimitsAreRejectedAndPreviousConfigurationStaysIntact() {
        admin.updateLimits(validCommand("Initial valid update"), "admin", "ADMIN");

        assertInvalid(
                new LimitsCommand(
                        "5000.00", "100.00", "1000.00", "2000.00", 30, 2, 5, "min above max"));
        assertInvalid(
                new LimitsCommand("-1.00", "100.00", "1000.00", "2000.00", 30, 2, 5, "negative"));
        assertInvalid(
                new LimitsCommand("5.00", "100.00", "2000.00", "1000.00", 30, 2, 5, "daily order"));
        assertInvalid(
                new LimitsCommand("5.00", "100.00", "1000.00", "2000.00", 0, 2, 5, "zero window"));
        assertInvalid(
                new LimitsCommand("5.00", "100.00", "1000.00", "2000.00", 30, 0, 5, "zero max"));
        assertInvalid(
                new LimitsCommand("5.00", "100.00", "1000.00", "2000.00", 30, 2, 0, "zero block"));
        assertInvalid(
                new LimitsCommand("abc", "100.00", "1000.00", "2000.00", 30, 2, 5, "bad money"));
        assertInvalid(
                new LimitsCommand(null, "100.00", "1000.00", "2000.00", 30, 2, 5, "missing min"));
        assertInvalid(
                new LimitsCommand(
                        "5.00", "100.00", "1000.00", "2000.00", null, 2, 5, "missing window"));

        assertThat(admin.getLimits().dailyLimitBasic()).isEqualTo(Money.of("1000.00"));
        assertThat(admin.getLimits().velocityWindowSeconds()).isEqualTo(30);
        assertThat(events).hasSize(1);
        assertThat(repository.findAllSettings())
                .containsEntry(FraudPolicy.KEY_DAILY_LIMIT_BASIC, "1000.00");
    }

    @Test
    void blankReasonFallsBackToGeneratedChangeSummary() {
        admin.updateLimits(validCommand("  "), "admin", "ADMIN");

        AdminActionPerformed event = (AdminActionPerformed) events.get(0);
        assertThat(event.reason()).isNotBlank();
        assertThat(event.reason()).contains("1000.00");
    }

    private void assertInvalid(LimitsCommand command) {
        assertThatThrownBy(() -> admin.updateLimits(command, "admin", "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_LIMIT"));
    }

    private static LimitsCommand validCommand(String reason) {
        return new LimitsCommand("5.00", "10000.00", "1000.00", "30000.00", 30, 2, 10, reason);
    }
}
