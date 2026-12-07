package com.paylink.integration;

import com.paylink.shared.Money;
import java.util.Map;

/** Request passed to {@link BillerGateway#pay(BillPaymentRequest)}. */
public record BillPaymentRequest(
        String paymentRef, String serviceCode, Map<String, String> inputs, Money amount) {}
