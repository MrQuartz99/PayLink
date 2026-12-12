package com.paylink.accounts.application;

import com.paylink.accounts.domain.CardCharger;
import com.paylink.shared.Money;
import org.springframework.stereotype.Service;

/**
 * Simulated card adapter (plan E9): declines exactly the amounts listed in {@code
 * paylink.accounts.simulated-card.declined-amounts}, accepts everything else. Deterministic so
 * tests and demos can trigger a decline without any external system.
 */
@Service
public class SimulatedCardCharger implements CardCharger {

    private final AccountsProperties accountsProperties;

    public SimulatedCardCharger(AccountsProperties accountsProperties) {
        this.accountsProperties = accountsProperties;
    }

    @Override
    public boolean charge(Money amount) {
        return accountsProperties.simulatedCard().declinedAmounts().stream()
                .map(Money::of)
                .noneMatch(amount::equals);
    }
}
