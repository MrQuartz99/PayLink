package com.paylink.shared;

/** Thrown when a domain or business rule is violated (mapped to HTTP 422). */
public class BusinessRuleException extends PayLinkException {

    public BusinessRuleException(String code, String message) {
        super(code, message);
    }
}
