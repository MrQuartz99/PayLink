package com.paylink.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain outbound port (plain Java interface): defines persistence lookups required by the {@code
 * catalog} domain without leaking JPA or Spring Data types into domain/application logic.
 */
public interface BillerRepository {

    List<Biller> findAllActive();

    Optional<ServiceWithBiller> findServiceById(UUID serviceId);

    record ServiceWithBiller(BillerService service, boolean billerActive) {}
}
