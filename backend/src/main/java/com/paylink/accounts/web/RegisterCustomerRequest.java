package com.paylink.accounts.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request body for {@code POST /api/v1/customers} (FR-1). Password max 72 chars = BCrypt limit. */
public record RegisterCustomerRequest(
        @NotBlank @Size(min = 3, max = 100) String fullName,
        @NotBlank @Pattern(regexp = "^01[0125]\\d{8}$") String phone,
        @NotBlank @Email @Size(max = 120) String email,
        @NotBlank @Size(min = 8, max = 72) String password) {}
