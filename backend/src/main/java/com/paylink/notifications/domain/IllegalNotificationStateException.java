package com.paylink.notifications.domain;

/** Thrown when a notification delivery is asked to leave a terminal status. */
public class IllegalNotificationStateException extends RuntimeException {

    public IllegalNotificationStateException(String message) {
        super(message);
    }
}
