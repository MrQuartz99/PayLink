package com.paylink.integration.electroco;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Creates the HMAC-SHA256 authentication headers required by ElectroCo API v2. */
final class ElectroCoRequestSigner {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    private final SecretKeySpec secretKey;

    ElectroCoRequestSigner(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("ElectroCo API secret must not be blank");
        }
        this.secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String sign(String timestamp, String method, String path, String rawBody) {
        String canonicalRequest =
                timestamp
                        + "."
                        + method.toUpperCase(java.util.Locale.ROOT)
                        + "."
                        + path
                        + "."
                        + rawBody;
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secretKey);
            byte[] digest = mac.doFinal(canonicalRequest.getBytes(StandardCharsets.UTF_8));
            return SIGNATURE_PREFIX + HexFormat.of().formatHex(digest);
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("Could not sign ElectroCo request", exception);
        }
    }
}
