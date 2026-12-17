package com.paylink.fraud.application;

import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.shared.Money;
import java.util.Objects;

/** Builds the default {@link FraudPolicy} from {@link FraudProperties} for runtime overrides. */
final class FraudDefaults {

    private FraudDefaults() {}

    static FraudPolicy from(FraudProperties properties) {
        Objects.requireNonNull(properties, "properties must not be null");
        return new FraudPolicy(
                Money.of(properties.singlePaymentMin()),
                Money.of(properties.singlePaymentMax()),
                Money.of(properties.dailyLimitBasic()),
                Money.of(properties.dailyLimitVerified()),
                Math.toIntExact(properties.velocityWindow().toSeconds()),
                properties.velocityMaxPayments(),
                Math.toIntExact(properties.velocityBlock().toMinutes()));
    }
}
