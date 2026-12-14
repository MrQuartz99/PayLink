package com.paylink.payments.domain;

import com.paylink.payments.PayCommand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** Computes a deterministic SHA-256 hex digest of a {@link PayCommand} for FR-10 idempotency. */
public final class PaymentRequestHasher {

    private PaymentRequestHasher() {}

    public static String hash(PayCommand cmd) {
        Objects.requireNonNull(cmd, "cmd must not be null");
        String canonical =
                "inquiryId="
                        + cmd.inquiryId()
                        + "|customerId="
                        + cmd.customerId()
                        + "|agentId="
                        + (cmd.agentId() == null ? "" : cmd.agentId());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
