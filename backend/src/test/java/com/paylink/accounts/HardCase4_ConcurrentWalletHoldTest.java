package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.WalletOpening;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Hard case 4 (brief 2.7): concurrent holds on one wallet; pessimistic {@code SELECT ... FOR
 * UPDATE} (ADR-0001 decision 6) lets exactly one win. Ten threads race to hold 352.50 against a
 * 400.00 balance: exactly one succeeds, nine get {@code InsufficientFundsException}, and the
 * available balance never goes negative.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class HardCase4_ConcurrentWalletHoldTest {

    @Autowired private WalletService walletService;
    @Autowired private WalletOpening walletOpening;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentHoldsLetExactlyOneWin() throws Exception {
        UUID walletId = walletOpening.open(UUID.randomUUID(), WalletOwnerType.CUSTOMER);
        walletService.credit(walletId, Money.of("400.00"), LedgerEntryType.TOP_UP, "OPENING");

        int threads = 10;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficientFunds = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < threads; i++) {
                int index = i;
                futures.add(
                        executor.submit(
                                () -> {
                                    ready.countDown();
                                    try {
                                        startGate.await();
                                        walletService.hold(
                                                walletId, Money.of("352.50"), "PAY-HC4-" + index);
                                        successes.incrementAndGet();
                                    } catch (InsufficientFundsException expectedForLosers) {
                                        insufficientFunds.incrementAndGet();
                                    } catch (Throwable t) {
                                        if (t instanceof InterruptedException) {
                                            Thread.currentThread().interrupt();
                                        }
                                        unexpected.add(t);
                                    }
                                }));
            }
            // Release all ten threads at once so the holds really race on the wallet row lock.
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(unexpected).isEmpty();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(insufficientFunds.get()).isEqualTo(9);

        WalletBalance balance = walletService.balanceOf(walletId);
        assertThat(balance.available()).isEqualTo(Money.of("47.50"));
        assertThat(balance.held()).isEqualTo(Money.of("352.50"));

        Integer holdLedgerRows =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM accounts.ledger_entry"
                                + " WHERE wallet_id = ? AND type = 'HOLD'",
                        Integer.class,
                        walletId);
        assertThat(holdLedgerRows).isEqualTo(1);

        Integer activeHolds =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM accounts.hold"
                                + " WHERE wallet_id = ? AND status = 'ACTIVE'",
                        Integer.class,
                        walletId);
        assertThat(activeHolds).isEqualTo(1);
    }
}
