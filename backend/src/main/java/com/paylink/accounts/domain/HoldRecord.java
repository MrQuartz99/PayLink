package com.paylink.accounts.domain;

import com.paylink.shared.Money;
import java.util.UUID;

/** A hold as the application service sees it (domain view of the hold row). */
public record HoldRecord(
        UUID id, UUID walletId, Money amount, String reference, HoldStatus status) {}
