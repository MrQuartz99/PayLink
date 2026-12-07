package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Public API DTO representing a quoted bill inquiry. */
public record BillInquiryView(
        UUID inquiryId,
        UUID serviceId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        Instant expiresAt) {}
