package com.paylink.catalog;

import java.util.List;
import java.util.UUID;

/** Public API DTO describing an active biller and its active services. */
public record BillerInfo(
        UUID id, String code, String name, BillerCategory category, List<ServiceInfo> services) {}
