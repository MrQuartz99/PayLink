package com.paylink.catalog;

import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;

/** Public API DTO describing a biller service and its validation rules. */
public record ServiceInfo(
        UUID id,
        UUID billerId,
        String billerCode,
        String code,
        String name,
        Money minAmount,
        Money maxAmount,
        boolean active,
        boolean billerActive,
        List<InputFieldInfo> inputFields) {}
