package com.paylink.payments.web;

import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundStatus;
import java.time.Instant;
import java.util.UUID;

/** Response DTO for a FR-27 {@link RefundRequest}. */
public record RefundRequestDto(
        UUID id,
        UUID paymentId,
        RefundStatus status,
        String requestReason,
        String decisionReason,
        UUID requestedBy,
        UUID reviewedBy,
        Instant requestedAt,
        Instant reviewedAt) {

    public static RefundRequestDto from(RefundRequest request) {
        if (request == null) {
            return null;
        }
        return new RefundRequestDto(
                request.id(),
                request.paymentId(),
                request.status(),
                request.requestReason(),
                request.decisionReason(),
                request.requestedBy(),
                request.reviewedBy(),
                request.requestedAt(),
                request.reviewedAt());
    }
}
