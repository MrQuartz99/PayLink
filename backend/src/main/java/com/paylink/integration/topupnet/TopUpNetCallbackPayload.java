package com.paylink.integration.topupnet;

import java.time.Instant;

/** Payload defined by docs/billers/topupnet.md section 6. */
public record TopUpNetCallbackPayload(
        String eventId,
        String paymentRef,
        String billerReference,
        String status,
        String amount,
        String currency,
        String errorCode,
        String message,
        Instant occurredAt) {}
