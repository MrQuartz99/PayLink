package com.paylink.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.accounts.InsufficientFundsException;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Graded TDD feature (issue #30): a wallet's balances come only from its ledger lines, and a hold
 * above the available balance is rejected (plan section 4.1). Written first, before the
 * implementation (AGENTS.md section 3).
 */
class WalletTest {

    private static final UUID WALLET_ID = UUID.fromString("55555555-0000-4000-8000-000000000001");

    private static LedgerLine topUp(String amount) {
        return LedgerLine.credit(LedgerEntryType.TOP_UP, Money.of(amount), "TOP-UP-1");
    }

    @Test
    void availableIsTheSumOfAvailableDeltas() {
        Wallet wallet =
                Wallet.fromLedger(
                        WALLET_ID,
                        List.of(
                                topUp("500.00"),
                                LedgerLine.credit(
                                        LedgerEntryType.TOP_UP, Money.of("250.50"), "TOP-UP-2")));

        assertThat(wallet.available()).isEqualTo(Money.of("750.50"));
        assertThat(wallet.held()).isEqualTo(Money.zero());
    }

    @Test
    void holdMovesMoneyFromAvailableToHeld() {
        LedgerLine topUp = topUp("500.00");
        Wallet before = Wallet.fromLedger(WALLET_ID, List.of(topUp));

        LedgerLine hold = before.placeHold(Money.of("352.50"), "PAY-1");
        Wallet after = Wallet.fromLedger(WALLET_ID, List.of(topUp, hold));

        assertThat(hold.availableDelta()).isEqualTo(Money.of("-352.50"));
        assertThat(hold.heldDelta()).isEqualTo(Money.of("352.50"));
        assertThat(after.available()).isEqualTo(Money.of("147.50"));
        assertThat(after.held()).isEqualTo(Money.of("352.50"));
    }

    @Test
    void captureRemovesHeldMoney() {
        LedgerLine topUp = topUp("500.00");
        LedgerLine hold = LedgerLine.hold(Money.of("352.50"), "PAY-1");
        LedgerLine capture = LedgerLine.capture(Money.of("352.50"), "PAY-1");

        Wallet wallet = Wallet.fromLedger(WALLET_ID, List.of(topUp, hold, capture));

        assertThat(wallet.available()).isEqualTo(Money.of("147.50"));
        assertThat(wallet.held()).isEqualTo(Money.zero());
    }

    @Test
    void releaseReturnsHeldMoneyToAvailable() {
        LedgerLine topUp = topUp("500.00");
        LedgerLine hold = LedgerLine.hold(Money.of("352.50"), "PAY-1");
        LedgerLine release = LedgerLine.release(Money.of("352.50"), "PAY-1");

        Wallet wallet = Wallet.fromLedger(WALLET_ID, List.of(topUp, hold, release));

        assertThat(wallet.available()).isEqualTo(Money.of("500.00"));
        assertThat(wallet.held()).isEqualTo(Money.zero());
    }

    @Test
    void holdEqualToAvailableIsAllowed() {
        LedgerLine topUp = topUp("100.00");
        Wallet before = Wallet.fromLedger(WALLET_ID, List.of(topUp));

        LedgerLine hold = before.placeHold(Money.of("100.00"), "PAY-1");
        Wallet after = Wallet.fromLedger(WALLET_ID, List.of(topUp, hold));

        assertThat(after.available()).isEqualTo(Money.zero());
        assertThat(after.held()).isEqualTo(Money.of("100.00"));
    }

    @Test
    void holdAboveAvailableIsRejected() {
        Wallet wallet = Wallet.fromLedger(WALLET_ID, List.of(topUp("100.00")));

        assertThatThrownBy(() -> wallet.placeHold(Money.of("100.01"), "PAY-1"))
                .isInstanceOfSatisfying(
                        InsufficientFundsException.class,
                        e -> assertThat(e.code()).isEqualTo("INSUFFICIENT_FUNDS"));

        // The rejected hold changed nothing.
        assertThat(wallet.available()).isEqualTo(Money.of("100.00"));
        assertThat(wallet.held()).isEqualTo(Money.zero());
    }

    @Test
    void heldMoneyCannotBeHeldAgain() {
        LedgerLine topUp = topUp("400.00");
        Wallet before = Wallet.fromLedger(WALLET_ID, List.of(topUp));
        LedgerLine firstHold = before.placeHold(Money.of("352.50"), "PAY-1");
        Wallet afterFirstHold = Wallet.fromLedger(WALLET_ID, List.of(topUp, firstHold));

        assertThatThrownBy(() -> afterFirstHold.placeHold(Money.of("352.50"), "PAY-2"))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void nonPositiveAmountsAreRejected() {
        Wallet wallet = Wallet.fromLedger(WALLET_ID, List.of(topUp("100.00")));

        assertThatThrownBy(() -> wallet.placeHold(Money.zero(), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> wallet.placeHold(Money.of("-1.00"), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LedgerLine.credit(LedgerEntryType.TOP_UP, Money.zero(), "R-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> LedgerLine.credit(LedgerEntryType.TOP_UP, Money.of("-1.00"), "R-1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void creditRejectsNonCreditTypes() {
        assertThatThrownBy(
                        () -> LedgerLine.credit(LedgerEntryType.HOLD, Money.of("10.00"), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                LedgerLine.credit(
                                        LedgerEntryType.CAPTURE, Money.of("10.00"), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ofBalancesReturnsTheGivenBalances() {
        Wallet wallet = Wallet.ofBalances(WALLET_ID, Money.of("47.50"), Money.of("352.50"));

        assertThat(wallet.walletId()).isEqualTo(WALLET_ID);
        assertThat(wallet.available()).isEqualTo(Money.of("47.50"));
        assertThat(wallet.held()).isEqualTo(Money.of("352.50"));
    }
}
