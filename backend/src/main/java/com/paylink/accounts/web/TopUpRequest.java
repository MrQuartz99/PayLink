package com.paylink.accounts.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request body for {@code POST /api/v1/wallets/me/top-ups}. Amount is a decimal string (never a
 * JSON number); the pattern rejects values like {@code "abc"} or {@code "1.234"} as a 400.
 */
public record TopUpRequest(
        @NotBlank @Pattern(regexp = "^\\d{1,17}(\\.\\d{1,2})?$") String amount) {}
