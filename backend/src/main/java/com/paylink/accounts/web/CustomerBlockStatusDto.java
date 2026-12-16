package com.paylink.accounts.web;

import com.paylink.accounts.CustomerProfile;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Result of a support block/unblock action (FR-21). */
public record CustomerBlockStatusDto(
        @Schema(example = "33333333-0000-4000-8000-000000000001") UUID id,
        @Schema(description = "True while the account has an active block", example = "true")
                boolean blocked,
        @Schema(
                        description = "Block expiry, or null when the account is active",
                        example = "9999-12-31T23:59:59Z")
                Instant blockedUntil) {

    public static CustomerBlockStatusDto from(CustomerProfile profile) {
        Instant blockedUntil = profile.blockedUntil();
        return new CustomerBlockStatusDto(profile.id(), blockedUntil != null, blockedUntil);
    }
}
