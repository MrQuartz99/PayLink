package com.paylink.fraud.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.accounts.VerificationLevel;
import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.fraud.domain.FraudSettingRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FraudPolicyCheckServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    private FraudSettingRepository settingRepository;
    private FraudPolicyCheckService service;

    @BeforeEach
    void setUp() {
        settingRepository = mock(FraudSettingRepository.class);
        FraudProperties properties =
                new FraudProperties(
                        new BigDecimal("5.00"),
                        new BigDecimal("10000.00"),
                        new BigDecimal("5000.00"),
                        new BigDecimal("30000.00"),
                        Duration.ofSeconds(60),
                        5,
                        Duration.ofMinutes(10));
        service = new FraudPolicyCheckService(settingRepository, properties);
    }

    @Test
    void fallsBackToFraudPropertiesWhenDatabaseSettingsAreMissing() {
        when(settingRepository.findAllSettings()).thenReturn(Map.of());

        FraudResult allowed = service.check(request(Money.of("5000.00"), Money.zero(), 4));
        FraudResult dailyExceeded =
                service.check(request(Money.of("200.01"), Money.of("4800.00"), 0));

        assertThat(allowed.passed()).isTrue();
        assertThat(dailyExceeded.passed()).isFalse();
        assertThat(dailyExceeded.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
    }

    @Test
    void overridesDefaultsWithDatabaseSettingsPerKey() {
        when(settingRepository.findAllSettings())
                .thenReturn(
                        Map.of(
                                FraudPolicy.KEY_DAILY_LIMIT_BASIC, "1000.00",
                                FraudPolicy.KEY_VELOCITY_MAX_PAYMENTS, "2"));

        FraudResult dailyOverridden =
                service.check(request(Money.of("600.00"), Money.of("500.00"), 0));
        FraudResult velocityOverridden =
                service.check(request(Money.of("100.00"), Money.zero(), 2));
        FraudResult singlePaymentStillFromFallback =
                service.check(request(Money.of("4.99"), Money.zero(), 0));

        assertThat(dailyOverridden.passed()).isFalse();
        assertThat(dailyOverridden.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat(velocityOverridden.passed()).isFalse();
        assertThat(velocityOverridden.code()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
        assertThat(singlePaymentStillFromFallback.passed()).isFalse();
        assertThat(singlePaymentStillFromFallback.code())
                .isEqualTo("SINGLE_PAYMENT_LIMIT_EXCEEDED");
    }

    @Test
    void fallsBackToFraudPropertiesWhenDatabaseSettingsAreInvalid() {
        when(settingRepository.findAllSettings())
                .thenReturn(Map.of(FraudPolicy.KEY_DAILY_LIMIT_BASIC, "not-a-number"));

        FraudResult dailyExceeded =
                service.check(request(Money.of("200.01"), Money.of("4800.00"), 0));

        assertThat(dailyExceeded.passed()).isFalse();
        assertThat(dailyExceeded.code()).isEqualTo("DAILY_LIMIT_EXCEEDED");
    }

    @Test
    void fallsBackToFraudPropertiesWhenDatabaseSettingsBreakInvariants() {
        when(settingRepository.findAllSettings())
                .thenReturn(Map.of(FraudPolicy.KEY_SINGLE_PAYMENT_MIN, "20000.00"));

        FraudResult allowed = service.check(request(Money.of("350.00"), Money.zero(), 0));

        assertThat(allowed.passed()).isTrue();
    }

    private static FraudCheckRequest request(
            Money amount, Money paidToday, int paymentsLastMinute) {
        return new FraudCheckRequest(
                UUID.randomUUID(),
                amount,
                VerificationLevel.BASIC,
                null,
                paidToday,
                paymentsLastMinute,
                NOW);
    }
}
