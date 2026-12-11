package com.paylink.integration.topupnet;

import com.paylink.integration.application.IntegrationProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/** Receives and authenticates asynchronous TopUpNet completion callbacks. */
@RestController
@RequestMapping("/api/v1/callbacks/topupnet")
@Tag(name = "Biller callbacks")
public class TopUpNetCallbackController {

    private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackController.class);

    private final IntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final TopUpNetCallbackService callbackService;

    public TopUpNetCallbackController(
            IntegrationProperties properties,
            ObjectMapper objectMapper,
            TopUpNetCallbackService callbackService) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.callbackService = callbackService;
    }

    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Receive a signed TopUpNet payment callback")
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(name = "X-TopUpNet-Timestamp", required = false) String timestamp,
            @RequestHeader(name = "X-TopUpNet-Signature", required = false) String signature,
            @RequestBody byte[] rawBody) {
        String secret = properties.biller("topupnet").callbackSecret();
        Duration timestampWindow = properties.biller("topupnet").callbackTimestampWindow();
        if (secret == null
                || secret.isBlank()
                || timestampWindow == null
                || !validSignature(secret, timestamp, signature, rawBody, timestampWindow)) {
            log.warn("Rejected TopUpNet callback because its HMAC signature is invalid");
            throw new InvalidCallbackSignatureException();
        }

        TopUpNetCallbackPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, TopUpNetCallbackPayload.class);
        } catch (Exception exception) {
            throw new InvalidCallbackPayloadException();
        }
        if (payload.occurredAt() == null) {
            payload =
                    new TopUpNetCallbackPayload(
                            payload.eventId(),
                            payload.paymentRef(),
                            payload.billerReference(),
                            payload.status(),
                            payload.amount(),
                            payload.currency(),
                            payload.errorCode(),
                            payload.message(),
                            Instant.now());
        }

        TopUpNetCallbackService.CallbackResult result;
        try {
            result = callbackService.accept(payload);
        } catch (IllegalArgumentException exception) {
            throw new InvalidCallbackPayloadException();
        }
        return ResponseEntity.ok(
                Map.of(
                        "received", true,
                        "paymentRef", result.paymentRef(),
                        "status", result.status()));
    }

    @ExceptionHandler(InvalidCallbackSignatureException.class)
    public ResponseEntity<ProblemDetail> invalidSignature() {
        return problem(
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                "Callback signature is invalid",
                "INVALID_CALLBACK_SIGNATURE");
    }

    @ExceptionHandler(InvalidCallbackPayloadException.class)
    public ResponseEntity<ProblemDetail> invalidPayload() {
        return problem(
                HttpStatus.BAD_REQUEST,
                "Bad Request",
                "Callback payload is invalid",
                "INVALID_CALLBACK_PAYLOAD");
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return ResponseEntity.status(status).body(problem);
    }

    private static boolean validSignature(
            String secret,
            String timestamp,
            String suppliedSignature,
            byte[] rawBody,
            Duration timestampWindow) {
        if (!isFreshTimestamp(timestamp, timestampWindow, Instant.now())
                || suppliedSignature == null
                || !suppliedSignature.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            byte[] expected = mac.doFinal(rawBody);
            byte[] supplied =
                    HexFormat.of().parseHex(suppliedSignature.substring("sha256=".length()));
            return MessageDigest.isEqual(expected, supplied);
        } catch (Exception exception) {
            return false;
        }
    }

    static boolean isFreshTimestamp(String timestamp, Duration window, Instant now) {
        if (timestamp == null || timestamp.isBlank() || window == null || window.isNegative()) {
            return false;
        }
        try {
            Instant signedAt = Instant.parse(timestamp);
            return !signedAt.isBefore(now.minus(window)) && !signedAt.isAfter(now.plus(window));
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    private static final class InvalidCallbackSignatureException extends RuntimeException {}

    private static final class InvalidCallbackPayloadException extends RuntimeException {}
}
