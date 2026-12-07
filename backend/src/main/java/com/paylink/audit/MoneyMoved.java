package com.paylink.audit;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Domain event published whenever a wallet ledger entry moves money. */
public record MoneyMoved(
        UUID walletId,
        UUID ledgerEntryId,
        String entryType,
        Money amount,
        String reference,
        String actor,
        Instant occurredAt) {}
