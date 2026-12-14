package com.paylink.fraud.application;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudCheckService;
import com.paylink.fraud.FraudResult;
import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.fraud.domain.FraudSettingRepository;
import com.paylink.shared.Money;
import java.time.Duration;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Application layer implementation of {@link FraudCheckService}. Builds the active {@link
 * FraudPolicy} from {@code fraud.fraud_setting} (falling back per key to {@link FraudProperties})
 * and evaluates the fraud rule chain.
 */
@Service
@Primary
public class FraudPolicyCheckService implements FraudCheckService {

    private static final Logger log = LoggerFactory.getLogger(FraudPolicyCheckService.class);

    private final FraudSettingRepository settingRepository;
    private final FraudPolicy defaultPolicy;

    public FraudPolicyCheckService(
            FraudSettingRepository settingRepository, FraudProperties properties) {
        this.settingRepository =
                Objects.requireNonNull(settingRepository, "settingRepository must not be null");
        Objects.requireNonNull(properties, "properties must not be null");
        this.defaultPolicy =
                new FraudPolicy(
                        Money.of(properties.singlePaymentMin()),
                        Money.of(properties.singlePaymentMax()),
                        Money.of(properties.dailyLimitBasic()),
                        Money.of(properties.dailyLimitVerified()),
                        Math.toIntExact(properties.velocityWindow().toSeconds()),
                        properties.velocityMaxPayments(),
                        Math.toIntExact(properties.velocityBlock().toMinutes()));
    }

    @Override
    public FraudResult check(FraudCheckRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        return currentPolicy().buildRuleChain().check(request);
    }

    @Override
    public Duration velocityWindow() {
        return Duration.ofSeconds(currentPolicy().velocityWindowSeconds());
    }

    /**
     * Reads {@code fraud.fraud_setting}; if a stored value cannot be parsed or breaks a policy
     * invariant (e.g. min above max), uses the configured defaults instead of failing every
     * payment.
     */
    private FraudPolicy currentPolicy() {
        try {
            return FraudPolicy.fromSettings(settingRepository.findAllSettings(), defaultPolicy);
        } catch (IllegalArgumentException ex) {
            log.warn(
                    "Invalid fraud.fraud_setting values, using paylink.fraud defaults: {}",
                    ex.getMessage());
            return defaultPolicy;
        }
    }
}
