package com.paylink.integration.topupnet;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerResultReceived;
import com.paylink.payments.application.BillerResultEventListener;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Stores a TopUpNet callback in real PostgreSQL (issue #90). The unit tests never reached the
 * insert, so a timestamp the JDBC driver cannot bind left every TopUpNet payment in SENT_TO_BILLER
 * in the Docker Compose stack.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class TopUpNetCallbackPersistenceTest {

    @Autowired private TopUpNetCallbackService callbackService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEvents events;

    // Payments is out of scope here: the callback reference does not exist as a payment.
    @MockitoBean private BillerResultEventListener paymentsListener;

    @Test
    void storesCallbackWithItsTimestampAndAppliesItOnce() {
        String eventId = "EVT-" + UUID.randomUUID();
        String paymentRef = "PAY-" + UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-12-18T14:47:03Z");
        TopUpNetCallbackPayload callback =
                new TopUpNetCallbackPayload(
                        eventId,
                        paymentRef,
                        "TNET-1",
                        "success",
                        "50.00",
                        "EGP",
                        null,
                        "Top-up delivered",
                        occurredAt);

        TopUpNetCallbackService.CallbackResult first = callbackService.accept(callback);
        TopUpNetCallbackService.CallbackResult second = callbackService.accept(callback);

        assertThat(first.status()).isEqualTo("PROCESSED");
        assertThat(second.status()).isEqualTo("DUPLICATE_IGNORED");
        Instant stored =
                jdbcTemplate.queryForObject(
                        "SELECT occurred_at FROM integration.biller_callback WHERE event_id = ?",
                        Instant.class,
                        eventId);
        assertThat(stored).isEqualTo(occurredAt);
        assertThat(events.stream(BillerResultReceived.class))
                .singleElement()
                .satisfies(
                        event -> {
                            assertThat(event.paymentRef()).isEqualTo(paymentRef);
                            assertThat(event.outcome()).isEqualTo(BillerOutcome.CONFIRMED);
                        });
    }
}
