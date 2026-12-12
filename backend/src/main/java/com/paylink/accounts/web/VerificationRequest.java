package com.paylink.accounts.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for {@code POST /api/v1/admin/customers/{id}/verification}: the audit reason. */
public record VerificationRequest(@NotBlank @Size(min = 3, max = 200) String reason) {}
