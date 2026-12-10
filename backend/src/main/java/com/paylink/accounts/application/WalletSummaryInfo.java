package com.paylink.accounts.application;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.WalletBalance;

/** Current wallet balances plus the owner's verification level (FR-3 summary shape). */
public record WalletSummaryInfo(WalletBalance balance, VerificationLevel level) {}
