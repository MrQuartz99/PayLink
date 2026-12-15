package com.paylink.catalog.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Request body for {@code PATCH /api/v1/admin/billers/{id}/services/{serviceId}} (FR-6): every
 * field optional except {@code reason}; the code cannot change (a sent {@code code} is ignored),
 * and {@code inputFields}, if sent, replaces the whole list.
 */
public record UpdateServiceRequest(
        @Size(min = 2, max = 80)
                @Pattern(
                        regexp = "^(?s).*\\S.*\\S.*$",
                        message = "must contain at least 2 non-blank characters")
                String name,
        @Pattern(regexp = "^\\d{1,17}(\\.\\d{1,2})?$") String minAmount,
        @Pattern(regexp = "^\\d{1,17}(\\.\\d{1,2})?$") String maxAmount,
        List<@Valid InputFieldRequest> inputFields,
        Boolean active,
        @NotBlank @Size(min = 3, max = 200) String reason) {}
