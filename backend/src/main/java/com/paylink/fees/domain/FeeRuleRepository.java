package com.paylink.fees.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain outbound port (plain Java) for loading and storing {@link FeeRule} configurations. */
public interface FeeRuleRepository {

    Optional<FeeRule> findActiveByServiceId(UUID serviceId);

    List<FeeRule> findAllRules();

    Optional<FeeRule> findRuleById(UUID id);

    Optional<FeeRule> findRuleByServiceId(UUID serviceId);

    FeeRule save(FeeRule rule);
}
