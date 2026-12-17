package com.paylink.catalog.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request body for {@code POST /api/v1/admin/billers} (FR-6). The biller code is fixed forever. */
public record CreateBillerRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,19}$") String code,
        @NotBlank
                @Size(min = 2, max = 80)
                @Pattern(
                        regexp = "^(?s).*\\S.*\\S.*$",
                        message = "must contain at least 2 non-blank characters")
                String name,
        // Parsed against the BillerCategory enum in the controller (single source of truth);
        // an unknown value is a 400 VALIDATION_FAILED there, not a bean-validation regex list.
        @NotBlank String category,
        @NotBlank @Size(min = 3, max = 200) String reason) {}
