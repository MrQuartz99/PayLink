package com.paylink.accounts.web;

import com.paylink.accounts.VerificationLevel;
import java.util.UUID;

/** Response body for successful registration (201). New customers are always BASIC. */
public record RegisteredCustomerDto(UUID customerId, UUID walletId, VerificationLevel level) {}
