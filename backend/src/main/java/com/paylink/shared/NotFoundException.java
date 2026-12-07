package com.paylink.shared;

/** Thrown when a requested entity does not exist (mapped to HTTP 404). */
public class NotFoundException extends PayLinkException {

    public NotFoundException(String code, String message) {
        super(code, message);
    }
}
