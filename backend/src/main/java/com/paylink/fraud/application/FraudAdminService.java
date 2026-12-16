package com.paylink.fraud.application;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.fraud.domain.FraudSettingRepository;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin use cases for runtime fraud-limit configuration (FR-24). Validates values through the
 * domain {@link FraudPolicy}, persists them to {@code fraud.fraud_setting} so the next check uses
 * them immediately, and publishes an audited {@link AdminActionPerformed} event.
 */
@Service
public class FraudAdminService {

    private static final Logger log = LoggerFactory.getLogger(FraudAdminService.class);

    private final FraudSettingRepository settingRepository;
    private final FraudPolicy defaultPolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public FraudAdminService(
            FraudSettingRepository settingRepository,
            FraudProperties properties,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.settingRepository =
                Objects.requireNonNull(settingRepository, "settingRepository must not be null");
        this.defaultPolicy = FraudDefaults.from(properties);
        this.eventPublisher =
                Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /** Raw admin input for updating the global fraud limits. */
    public record LimitsCommand(
            String singlePaymentMin,
            String singlePaymentMax,
            String dailyLimitBasic,
            String dailyLimitVerified,
            Integer velocityWindowSeconds,
            Integer velocityMaxPayments,
            Integer velocityBlockMinutes,
            String reason) {}

    /**
     * Returns the effective fraud policy, falling back to configured defaults if stored data is
     * invalid.
     */
    @Transactional(readOnly = true)
    public FraudPolicy getLimits() {
        try {
            return FraudPolicy.fromSettings(settingRepository.findAllSettings(), defaultPolicy);
        } catch (IllegalArgumentException ex) {
            log.warn(
                    "Invalid fraud.fraud_setting values, using paylink.fraud defaults: {}",
                    ex.getMessage());
            return defaultPolicy;
        }
    }

    @Transactional
    public FraudPolicy updateLimits(LimitsCommand command, String actor, String actorRole) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");

        Money singleMin = parseMoney(command.singlePaymentMin(), "singlePaymentMin");
        Money singleMax = parseMoney(command.singlePaymentMax(), "singlePaymentMax");
        Money dailyBasic = parseMoney(command.dailyLimitBasic(), "dailyLimitBasic");
        Money dailyVerified = parseMoney(command.dailyLimitVerified(), "dailyLimitVerified");
        if (command.velocityWindowSeconds() == null) {
            throw new BusinessRuleException("INVALID_LIMIT", "velocityWindowSeconds is required");
        }
        if (command.velocityMaxPayments() == null) {
            throw new BusinessRuleException("INVALID_LIMIT", "velocityMaxPayments is required");
        }
        if (command.velocityBlockMinutes() == null) {
            throw new BusinessRuleException("INVALID_LIMIT", "velocityBlockMinutes is required");
        }

        FraudPolicy policy;
        try {
            policy =
                    new FraudPolicy(
                            singleMin,
                            singleMax,
                            dailyBasic,
                            dailyVerified,
                            command.velocityWindowSeconds(),
                            command.velocityMaxPayments(),
                            command.velocityBlockMinutes());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleException(
                    "INVALID_LIMIT",
                    ex.getMessage() == null
                            ? "Invalid fraud limit configuration"
                            : ex.getMessage());
        }

        Instant now = Instant.now(clock);
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put(FraudPolicy.KEY_SINGLE_PAYMENT_MIN, amount(policy.singlePaymentMin()));
        settings.put(FraudPolicy.KEY_SINGLE_PAYMENT_MAX, amount(policy.singlePaymentMax()));
        settings.put(FraudPolicy.KEY_DAILY_LIMIT_BASIC, amount(policy.dailyLimitBasic()));
        settings.put(FraudPolicy.KEY_DAILY_LIMIT_VERIFIED, amount(policy.dailyLimitVerified()));
        settings.put(
                FraudPolicy.KEY_VELOCITY_WINDOW_SECONDS,
                Integer.toString(policy.velocityWindowSeconds()));
        settings.put(
                FraudPolicy.KEY_VELOCITY_MAX_PAYMENTS,
                Integer.toString(policy.velocityMaxPayments()));
        settings.put(
                FraudPolicy.KEY_VELOCITY_BLOCK_MINUTES,
                Integer.toString(policy.velocityBlockMinutes()));
        settingRepository.saveSettings(settings, now);

        String reason =
                command.reason() == null || command.reason().isBlank()
                        ? "Updated fraud limits: single "
                                + amount(policy.singlePaymentMin())
                                + "-"
                                + amount(policy.singlePaymentMax())
                                + ", daily basic "
                                + amount(policy.dailyLimitBasic())
                                + ", daily verified "
                                + amount(policy.dailyLimitVerified())
                                + ", velocity "
                                + policy.velocityMaxPayments()
                                + "/"
                                + policy.velocityWindowSeconds()
                                + "s"
                        : command.reason().trim();
        eventPublisher.publishEvent(
                new AdminActionPerformed(
                        actor,
                        actorRole,
                        "LIMITS_UPDATED",
                        "FRAUD_SETTING",
                        "GLOBAL",
                        reason,
                        now));
        return policy;
    }

    private static Money parseMoney(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("INVALID_LIMIT", label + " is required");
        }
        try {
            return Money.of(raw);
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException(
                    "INVALID_LIMIT", label + " must be a valid decimal amount");
        }
    }

    private static String amount(Money money) {
        return money.amount().toPlainString();
    }
}
