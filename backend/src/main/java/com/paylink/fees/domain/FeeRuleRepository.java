package com.paylink.fees.domain;

import java.util.Optional;
import java.util.UUID;

/** Domain outbound port (plain Java) for loading active {@link FeeRule} configurations. */
public interface FeeRuleRepository {

    Optional<FeeRule> findActiveByServiceId(UUID serviceId);
}
