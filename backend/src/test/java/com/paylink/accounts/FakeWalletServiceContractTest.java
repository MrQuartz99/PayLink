package com.paylink.accounts;

import com.paylink.shared.Money;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Runs the {@link WalletService} contract against the in-memory fake (plain unit test). */
class FakeWalletServiceContractTest extends WalletServiceContract {

    private FakeWalletService fake;

    @BeforeEach
    void createFake() {
        fake = new FakeWalletService();
    }

    @Override
    protected WalletService service() {
        return fake;
    }

    @Override
    protected UUID openWalletWith(UUID ownerId, Money initialAvailable) {
        return fake.openWallet(ownerId, initialAvailable);
    }
}
