package com.paylink.integration.topupnet;

import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerResultReceived;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stores callback event ids before publishing, so redelivery cannot apply a result twice. */
@Service
public class TopUpNetCallbackService {

    private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackService.class);

    public record CallbackResult(String paymentRef, String status) {}

    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public TopUpNetCallbackService(JdbcTemplate jdbcTemplate, ApplicationEventPublisher events) {
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional
    public CallbackResult accept(TopUpNetCallbackPayload callback) {
        if (callback.eventId() == null
                || callback.eventId().isBlank()
                || callback.paymentRef() == null
                || callback.paymentRef().isBlank()) {
            throw new IllegalArgumentException("eventId and paymentRef are required");
        }

        BillerOutcome outcome = mapStatus(callback.status());
        boolean inserted;
        try {
            String insertedId =
                    jdbcTemplate.queryForObject(
                            """
                            INSERT INTO integration.biller_callback
                                (event_id, payment_ref, biller_reference, status, amount, currency, error_code, message, occurred_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            ON CONFLICT (event_id) DO NOTHING
                            RETURNING event_id
                            """,
                            String.class,
                            callback.eventId(),
                            callback.paymentRef(),
                            callback.billerReference(),
                            callback.status().toUpperCase(Locale.ROOT),
                            callbackAmount(callback.amount()),
                            callback.currency(),
                            callback.errorCode(),
                            callback.message(),
                            timestampOf(callback.occurredAt()));
            inserted = insertedId != null;
        } catch (EmptyResultDataAccessException duplicate) {
            inserted = false;
        }

        if (!inserted) {
            String existingPaymentRef =
                    jdbcTemplate.queryForObject(
                            "SELECT payment_ref FROM integration.biller_callback WHERE event_id = ?",
                            String.class,
                            callback.eventId());
            if (!callback.paymentRef().equals(existingPaymentRef)) {
                throw new com.paylink.shared.ConflictException(
                        "CALLBACK_EVENT_ID_CONFLICT",
                        "Callback event id was reused for another payment");
            }
            log.info(
                    "Ignored duplicate TopUpNet callback event {} for {}",
                    callback.eventId(),
                    callback.paymentRef());
            return new CallbackResult(callback.paymentRef(), "DUPLICATE_IGNORED");
        }

        String errorCode =
                outcome == BillerOutcome.REFUSED
                        ? TopUpNetBillerGateway.mapErrorCode(callback.errorCode())
                        : null;
        events.publishEvent(
                new BillerResultReceived(
                        callback.paymentRef(),
                        "TOPUPNET",
                        outcome,
                        callback.billerReference(),
                        errorCode,
                        callback.message(),
                        callback.occurredAt()));

        return new CallbackResult(callback.paymentRef(), "PROCESSED");
    }

    /** The PostgreSQL driver cannot bind {@link java.time.Instant} directly; a Timestamp can. */
    private static Timestamp timestampOf(java.time.Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    static BigDecimal callbackAmount(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(value).setScale(2, RoundingMode.UNNECESSARY);
            if (amount.precision() > 19) {
                throw new IllegalArgumentException("Callback amount exceeds NUMERIC(19,2)");
            }
            return amount;
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "Callback amount must have no more than two decimal places", exception);
        }
    }

    private static BillerOutcome mapStatus(String status) {
        if (status == null) {
            throw new IllegalArgumentException("Callback status is required");
        }
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "SUCCESS" -> BillerOutcome.CONFIRMED;
            case "FAILED" -> BillerOutcome.REFUSED;
            default ->
                    throw new IllegalArgumentException(
                            "Unsupported TopUpNet callback status: " + status);
        };
    }
}
