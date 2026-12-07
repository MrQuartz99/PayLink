package com.paylink.integration;

/** Response returned by {@link BillerGateway#pay(BillPaymentRequest)} and status queries. */
public record BillPaymentResponse(
        BillerOutcome outcome, String billerReference, String errorCode, String message) {}
