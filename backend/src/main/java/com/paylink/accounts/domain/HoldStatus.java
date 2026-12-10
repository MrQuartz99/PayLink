package com.paylink.accounts.domain;

/** Hold life cycle: ACTIVE, then exactly one of CAPTURED / RELEASED (plan D5). */
public enum HoldStatus {
    ACTIVE,
    CAPTURED,
    RELEASED
}
