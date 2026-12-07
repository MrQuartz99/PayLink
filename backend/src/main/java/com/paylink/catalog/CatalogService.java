package com.paylink.catalog;

import java.util.List;
import java.util.UUID;

/**
 * Public API of the {@code catalog} module. Other modules depend only on this interface and its
 * root-package DTOs, never on {@code catalog.domain}, {@code catalog.application}, {@code
 * catalog.persistence}, or {@code catalog.web}.
 */
public interface CatalogService {

    /** Returns all active billers, each containing only its active services. */
    List<BillerInfo> activeBillers();

    /**
     * Looks up a service by id. Throws {@link com.paylink.shared.NotFoundException} ({@code
     * SERVICE_NOT_FOUND}) if not found.
     */
    ServiceInfo getService(UUID serviceId);
}
