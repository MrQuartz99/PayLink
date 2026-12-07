package com.paylink.shared;

/** Base runtime exception for domain and application errors carrying a stable machine code. */
public abstract class PayLinkException extends RuntimeException {

    private final String code;

    protected PayLinkException(String code, String message) {
        super(message);
        this.code = code;
    }

    protected PayLinkException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
