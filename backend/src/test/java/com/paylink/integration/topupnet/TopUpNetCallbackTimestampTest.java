package com.paylink.integration.topupnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TopUpNetCallbackTimestampTest {

    @Test
    void acceptsTimestampWithinConfiguredWindow() {
        Instant now = Instant.parse("2026-12-11T15:00:00Z");
        Duration window = Duration.ofMinutes(5);

        assertTrue(
                TopUpNetCallbackController.isFreshTimestamp("2026-12-11T14:56:00Z", window, now));
        assertTrue(
                TopUpNetCallbackController.isFreshTimestamp("2026-12-11T15:04:00Z", window, now));
    }

    @Test
    void rejectsStaleFutureAndMalformedTimestamps() {
        Instant now = Instant.parse("2026-12-11T15:00:00Z");
        Duration window = Duration.ofMinutes(5);

        assertFalse(
                TopUpNetCallbackController.isFreshTimestamp("2026-12-11T14:54:59Z", window, now));
        assertFalse(
                TopUpNetCallbackController.isFreshTimestamp("2026-12-11T15:05:01Z", window, now));
        assertFalse(TopUpNetCallbackController.isFreshTimestamp("not-a-timestamp", window, now));
    }

    @Test
    void mapsTopUpNetErrorsInsideTheTopUpNetAdapter() {
        assertEquals("INVALID_ACCOUNT", TopUpNetBillerGateway.mapErrorCode("TOP_INVALID_MSISDN"));
        assertEquals(
                "CARRIER_REJECTED", TopUpNetBillerGateway.mapErrorCode("TOP_CARRIER_REJECTED"));
    }

    @Test
    void storesCallbackAmountAsExactTwoDecimalBigDecimal() {
        assertEquals(new BigDecimal("50.00"), TopUpNetCallbackService.callbackAmount("50.00"));
        assertNull(TopUpNetCallbackService.callbackAmount(null));
        assertThrows(
                IllegalArgumentException.class,
                () -> TopUpNetCallbackService.callbackAmount("50.001"));
        assertThrows(
                IllegalArgumentException.class,
                () -> TopUpNetCallbackService.callbackAmount("100000000000000000.00"));
    }
}
