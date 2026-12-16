package com.paylink.notifications.domain;

/**
 * Outbound port for push delivery. Implementations throw a runtime exception when the provider does
 * not accept the message so the dispatcher can record and retry the failure.
 */
@FunctionalInterface
public interface PushSender {

    void send(String recipient, String body);
}
