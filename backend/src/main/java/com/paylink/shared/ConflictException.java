package com.paylink.shared;

/** Thrown on duplicate or conflicting state changes such as idempotency mismatches (HTTP 409). */
public class ConflictException extends PayLinkException {

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
