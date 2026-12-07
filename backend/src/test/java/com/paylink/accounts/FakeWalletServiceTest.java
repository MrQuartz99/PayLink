package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member A): extend WalletServiceContract
class FakeWalletServiceTest {

    @Test
    void holdsCapturesReleasesCreditsAndRejectsInsufficientFunds() {
        FakeWalletService walletService = new FakeWalletService();
        UUID ownerId = UUID.randomUUID();
        UUID walletId = walletService.openWallet(ownerId, Money.of("500.00"));

        assertThat(walletService.walletIdOf(ownerId)).isEqualTo(walletId);

        UUID holdId = walletService.hold(walletId, Money.of("352.50"), "PAY-1");
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.of("147.50"));
        assertThat(walletService.balanceOf(walletId).held()).isEqualTo(Money.of("352.50"));

        assertThatThrownBy(() -> walletService.hold(walletId, Money.of("200.00"), "PAY-2"))
                .isInstanceOf(InsufficientFundsException.class);

        walletService.capture(holdId);
        walletService.capture(holdId); // idempotent
        assertThat(walletService.balanceOf(walletId).held()).isEqualTo(Money.zero());

        UUID hold2 = walletService.hold(walletId, Money.of("100.00"), "PAY-3");
        walletService.release(hold2);
        walletService.release(hold2); // idempotent
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.of("147.50"));

        walletService.credit(walletId, Money.of("10.00"), LedgerEntryType.REFUND, "RFD-1");
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.of("157.50"));
        assertThat(walletService.moneyMoved()).hasSize(6);
    }
}
