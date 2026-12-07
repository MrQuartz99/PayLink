package com.paylink.accounts;

import com.paylink.shared.BusinessRuleException;

/** Thrown when a wallet hold exceeds the available balance (HTTP 422). */
public class InsufficientFundsException extends BusinessRuleException {

    public InsufficientFundsException(String message) {
        super("INSUFFICIENT_FUNDS", message);
    }
}
