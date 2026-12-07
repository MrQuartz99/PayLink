package com.paylink.payments;

import java.util.UUID;

/** Command to execute a bill payment; {@code agentId} is null unless an agent pays. */
public record PayCommand(UUID inquiryId, UUID customerId, UUID agentId) {}
