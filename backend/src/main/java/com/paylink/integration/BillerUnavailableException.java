package com.paylink.integration;

import com.paylink.shared.BusinessRuleException;

/** Thrown when a biller is unreachable or times out during an inquiry call. */
public class BillerUnavailableException extends BusinessRuleException {

    public BillerUnavailableException(String message) {
        super("BILLER_UNAVAILABLE", message);
    }
}
