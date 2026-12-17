package com.paylink.catalog.application;

import com.paylink.catalog.InputFieldInfo;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;

/** One service inside an admin biller detail (FR-6), including disabled services. */
public record AdminServiceInfo(
        UUID id,
        String code,
        String name,
        Money minAmount,
        Money maxAmount,
        boolean active,
        List<InputFieldInfo> inputFields) {}
