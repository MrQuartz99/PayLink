package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Contract every {@link WalletService} implementation must satisfy (plan section 4.4): the
 * in-memory fake and the real JPA service run the same tests, so Member B's payments code behaves
 * identically against both. Each test opens a fresh wallet.
 *
 * <p>Deviation from the plan's hook sketch: {@link #openWalletWith} also takes the owner id,
 * because the {@code walletIdOf} test must look the wallet up by owner. The real subclass opens
 * through {@code WalletOpening} and credits an initial TOP_UP; the fake subclass uses {@code
 * FakeWalletService.openWallet}.
 */
abstract class WalletServiceContract {

    protected abstract WalletService service();

    protected abstract UUID openWalletWith(UUID ownerId, Money initialAvailable);

    private UUID walletWith(String initialAvailable) {
        return openWalletWith(UUID.randomUUID(), Money.of(initialAvailable));
    }

    private void assertBalance(UUID walletId, String available, String held) {
        WalletBalance balance = service().balanceOf(walletId);
        assertThat(balance.available()).isEqualTo(Money.of(available));
        assertThat(balance.held()).isEqualTo(Money.of(held));
    }

    @Test
    void holdMovesMoneyFromAvailableToHeld() {
        UUID walletId = walletWith("500.00");

        service().hold(walletId, Money.of("352.50"), "PAY-1");

        assertBalance(walletId, "147.50", "352.50");
    }

    @Test
    void holdAboveAvailableIsRejectedAndChangesNothing() {
        UUID walletId = walletWith("100.00");

        assertThatThrownBy(() -> service().hold(walletId, Money.of("100.01"), "PAY-1"))
                .isInstanceOfSatisfying(
                        InsufficientFundsException.class,
                        e -> assertThat(e.code()).isEqualTo("INSUFFICIENT_FUNDS"));
        assertBalance(walletId, "100.00", "0.00");
    }

    @Test
    void captureTwiceIsANoOpTheSecondTime() {
        UUID walletId = walletWith("500.00");
        UUID holdId = service().hold(walletId, Money.of("352.50"), "PAY-1");

        service().capture(holdId);
        service().capture(holdId); // retry: must not move money again (D5)

        assertBalance(walletId, "147.50", "0.00");
    }

    @Test
    void releaseTwiceIsANoOpTheSecondTime() {
        UUID walletId = walletWith("500.00");
        UUID holdId = service().hold(walletId, Money.of("352.50"), "PAY-1");

        service().release(holdId);
        service().release(holdId); // retry: must not move money again (D5)

        assertBalance(walletId, "500.00", "0.00");
    }

    @Test
    void captureAfterReleaseIsAConflict() {
        UUID walletId = walletWith("500.00");
        UUID holdId = service().hold(walletId, Money.of("352.50"), "PAY-1");
        service().release(holdId);

        assertThatThrownBy(() -> service().capture(holdId))
                .isInstanceOfSatisfying(
                        ConflictException.class,
                        e -> assertThat(e.code()).isEqualTo("HOLD_ALREADY_FINAL"));
        assertBalance(walletId, "500.00", "0.00"); // released money stays available, never spent
    }

    @Test
    void releaseAfterCaptureIsAConflict() {
        UUID walletId = walletWith("500.00");
        UUID holdId = service().hold(walletId, Money.of("352.50"), "PAY-1");
        service().capture(holdId);

        assertThatThrownBy(() -> service().release(holdId))
                .isInstanceOfSatisfying(
                        ConflictException.class,
                        e -> assertThat(e.code()).isEqualTo("HOLD_ALREADY_FINAL"));
        assertBalance(walletId, "147.50", "0.00"); // captured money stays spent
    }

    @Test
    void creditOfEachAllowedTypeAddsToAvailable() {
        UUID walletId = walletWith("0.00");

        service().credit(walletId, Money.of("10.00"), LedgerEntryType.TOP_UP, "TOP-1");
        service().credit(walletId, Money.of("10.00"), LedgerEntryType.FEE_INCOME, "FEE-1");
        service().credit(walletId, Money.of("10.00"), LedgerEntryType.COMMISSION, "COM-1");
        service().credit(walletId, Money.of("10.00"), LedgerEntryType.REFUND, "RFD-1");

        assertBalance(walletId, "40.00", "0.00");
    }

    @Test
    void creditWithNonCreditTypeIsRejected() {
        UUID walletId = walletWith("100.00");

        assertThatThrownBy(
                        () ->
                                service()
                                        .credit(
                                                walletId,
                                                Money.of("10.00"),
                                                LedgerEntryType.HOLD,
                                                "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertBalance(walletId, "100.00", "0.00");
    }

    @Test
    void nonPositiveCreditIsRejected() {
        UUID walletId = walletWith("100.00");

        assertThatThrownBy(
                        () ->
                                service()
                                        .credit(
                                                walletId,
                                                Money.zero(),
                                                LedgerEntryType.TOP_UP,
                                                "TOP-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                service()
                                        .credit(
                                                walletId,
                                                Money.of("-1.00"),
                                                LedgerEntryType.TOP_UP,
                                                "TOP-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertBalance(walletId, "100.00", "0.00");
    }

    @Test
    void nonPositiveHoldIsRejected() {
        UUID walletId = walletWith("100.00");

        assertThatThrownBy(() -> service().hold(walletId, Money.zero(), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service().hold(walletId, Money.of("-1.00"), "PAY-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertBalance(walletId, "100.00", "0.00");
    }

    @Test
    void unknownWalletIsNotFound() {
        UUID unknownWallet = UUID.randomUUID();

        assertThatThrownBy(() -> service().balanceOf(unknownWallet))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("WALLET_NOT_FOUND"));
    }

    @Test
    void unknownHoldIsNotFound() {
        UUID unknownHold = UUID.randomUUID();

        assertThatThrownBy(() -> service().capture(unknownHold))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("HOLD_NOT_FOUND"));
        assertThatThrownBy(() -> service().release(unknownHold))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("HOLD_NOT_FOUND"));
    }

    @Test
    void walletIdOfReturnsTheOpenedWallet() {
        UUID ownerId = UUID.randomUUID();
        UUID walletId = openWalletWith(ownerId, Money.of("25.00"));

        assertThat(service().walletIdOf(ownerId)).isEqualTo(walletId);
    }
}
