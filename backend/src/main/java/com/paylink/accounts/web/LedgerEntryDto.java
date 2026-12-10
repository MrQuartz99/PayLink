package com.paylink.accounts.web;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.application.LedgerEntryInfo;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * One ledger-history row (FR-3). {@code amount} is always positive: it is {@code
 * abs(availableDelta)}, or {@code abs(heldDelta)} for CAPTURE whose available delta is 0. {@code
 * signedDirection} is {@code +} for credits/releases and {@code -} for holds/captures.
 */
public record LedgerEntryDto(
        UUID id,
        LedgerEntryType type,
        String amount,
        String signedDirection,
        String reference,
        Instant createdAt) {

    public static LedgerEntryDto from(LedgerEntryInfo entry) {
        Money delta =
                entry.type() == LedgerEntryType.CAPTURE
                        ? entry.heldDelta()
                        : entry.availableDelta();
        String direction =
                switch (entry.type()) {
                    case TOP_UP, FEE_INCOME, COMMISSION, REFUND, HOLD_RELEASE -> "+";
                    case HOLD, CAPTURE -> "-";
                };
        return new LedgerEntryDto(
                entry.id(),
                entry.type(),
                Money.of(delta.amount().abs()).amount().toPlainString(),
                direction,
                entry.reference(),
                entry.createdAt());
    }
}
