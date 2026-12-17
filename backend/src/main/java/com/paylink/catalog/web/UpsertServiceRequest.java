package com.paylink.catalog.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Request body for creating a service under a biller (FR-6): {@code POST
 * /api/v1/admin/billers/{id}/services}. Money arrives as decimal strings and is validated as a
 * format here; the {@code minAmount > 0} / {@code maxAmount >= minAmount} rules are domain rules
 * ({@code ServiceDefinition}, plan F8).
 */
public record UpsertServiceRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,29}$") String code,
        @NotBlank
                @Size(min = 2, max = 80)
                @Pattern(
                        regexp = "^(?s).*\\S.*\\S.*$",
                        message = "must contain at least 2 non-blank characters")
                String name,
        @NotBlank @Pattern(regexp = "^\\d{1,17}(\\.\\d{1,2})?$") String minAmount,
        @NotBlank @Pattern(regexp = "^\\d{1,17}(\\.\\d{1,2})?$") String maxAmount,
        @NotNull List<@Valid InputFieldRequest> inputFields,
        @NotBlank @Size(min = 3, max = 200) String reason) {}
