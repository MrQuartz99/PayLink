package com.paylink.notifications.domain;

/** Thrown when a message template references a variable that was not supplied. */
public class TemplateRenderException extends RuntimeException {

    public TemplateRenderException(String message) {
        super(message);
    }
}
