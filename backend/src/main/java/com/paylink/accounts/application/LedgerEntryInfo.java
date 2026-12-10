package com.paylink.accounts.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** One ledger entry as the read service hands it to the web layer (amount/direction in the DTO). */
public record LedgerEntryInfo(
        UUID id,
        LedgerEntryType type,
        Money availableDelta,
        Money heldDelta,
        String reference,
        Instant createdAt) {}
