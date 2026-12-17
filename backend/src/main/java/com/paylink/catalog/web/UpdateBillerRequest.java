package com.paylink.catalog.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code PATCH /api/v1/admin/billers/{id}} (FR-6): every field optional except
 * {@code reason}. There is deliberately no {@code code} field: a code sent anyway is ignored and
 * the stored code never changes.
 */
public record UpdateBillerRequest(
        @Size(min = 2, max = 80)
                @Pattern(
                        regexp = "^(?s).*\\S.*\\S.*$",
                        message = "must contain at least 2 non-blank characters")
                String name,
        // Parsed against the BillerCategory enum in the controller, as on create.
        String category,
        Boolean active,
        @NotBlank @Size(min = 3, max = 200) String reason) {}
