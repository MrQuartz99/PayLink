package com.paylink.notifications.application;

/** Thrown when a notification message cannot be encoded to or decoded from broker JSON. */
public class NotificationSerializationException extends RuntimeException {

    public NotificationSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
