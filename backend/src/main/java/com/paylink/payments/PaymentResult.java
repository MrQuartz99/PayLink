package com.paylink.payments;

import com.paylink.shared.Money;

/** Public API DTO returned after initiating or replaying a payment request. */
public record PaymentResult(String reference, PaymentStatus status, Money total, String reason) {}
