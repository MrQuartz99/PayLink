package com.paylink.payments;

import java.util.Map;
import java.util.UUID;

/** Command to inquire a bill amount and quote fees before paying. */
public record InquiryCommand(UUID customerId, UUID serviceId, Map<String, String> inputs) {}
