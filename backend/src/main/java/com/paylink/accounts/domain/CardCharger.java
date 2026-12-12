package com.paylink.accounts.domain;

import com.paylink.shared.Money;

/** Outbound port for charging the simulated payment card behind wallet top-ups (FR-4). */
public interface CardCharger {

    /** Returns true when the (simulated) card accepted the charge. */
    boolean charge(Money amount);
}
