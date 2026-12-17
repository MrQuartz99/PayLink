package com.paylink.notifications;

/**
 * Delivery lifecycle of a single notification channel attempt set (FR-23). {@code DELIVERED} means
 * the provider accepted the message; {@code UNDELIVERED} is terminal after all attempts fail.
 */
public enum DeliveryStatus {
    PENDING,
    RETRYING,
    DELIVERED,
    UNDELIVERED
}
