package com.paylink.accounts;

import com.paylink.shared.Money;
import java.util.UUID;

/** Public API DTO representing current available and held balances for a wallet. */
public record WalletBalance(UUID walletId, Money available, Money held) {}
