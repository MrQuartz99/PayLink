package com.paylink.accounts.web;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.application.CustomerSummaryInfo;
import java.time.Instant;
import java.util.UUID;

/** Admin customer row (FR-2). Timestamps serialise as ISO-8601 UTC strings. */
public record CustomerSummaryDto(
        UUID id,
        String fullName,
        String phone,
        String email,
        VerificationLevel level,
        Instant blockedUntil,
        Instant createdAt) {

    public static CustomerSummaryDto from(CustomerSummaryInfo info) {
        return new CustomerSummaryDto(
                info.id(),
                info.fullName(),
                info.phone(),
                info.email(),
                info.level(),
                info.blockedUntil(),
                info.createdAt());
    }
}
