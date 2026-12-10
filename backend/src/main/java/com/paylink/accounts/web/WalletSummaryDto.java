package com.paylink.accounts.web;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.WalletBalance;
import com.paylink.shared.Money;

/**
 * Wallet summary response (FR-3/FR-4). Money fields are decimal strings with 2 decimals, built with
 * {@code toPlainString()} (plan E17).
 */
public record WalletSummaryDto(
        String walletId,
        String available,
        String held,
        String currency,
        VerificationLevel verificationLevel) {

    public static WalletSummaryDto of(WalletBalance balance, VerificationLevel level) {
        return new WalletSummaryDto(
                balance.walletId().toString(),
                balance.available().amount().toPlainString(),
                balance.held().amount().toPlainString(),
                Money.DEFAULT_CURRENCY,
                level);
    }
}
