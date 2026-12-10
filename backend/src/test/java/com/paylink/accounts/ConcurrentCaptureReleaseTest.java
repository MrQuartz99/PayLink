package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.WalletOpening;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.shared.ConflictException;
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
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Race regression test: capture and release on the same hold at the same moment (e.g. a late biller
 * callback capturing while a refund path releases). Exactly one call may succeed; the other must
 * get {@code ConflictException(HOLD_ALREADY_FINAL)} (plan D5). If both succeeded, the customer
 * would get the money back AND the biller would be paid, driving held negative.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConcurrentCaptureReleaseTest {

    @Autowired private WalletService walletService;
    @Autowired private WalletOpening walletOpening;
    @Autowired private JdbcTemplate jdbcTemplate;

    @RepeatedTest(10)
    void concurrentCaptureAndReleaseLetExactlyOneWin() throws Exception {
        UUID walletId = walletOpening.open(UUID.randomUUID(), WalletOwnerType.CUSTOMER);
        walletService.credit(walletId, Money.of("400.00"), LedgerEntryType.TOP_UP, "OPENING");
        UUID holdId = walletService.hold(walletId, Money.of("100.00"), "PAY-RACE");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger captureOk = new AtomicInteger();
        AtomicInteger captureConflict = new AtomicInteger();
        AtomicInteger releaseOk = new AtomicInteger();
        AtomicInteger releaseConflict = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            futures.add(
                    executor.submit(
                            () -> {
                                ready.countDown();
                                try {
                                    startGate.await();
                                    walletService.capture(holdId);
                                    captureOk.incrementAndGet();
                                } catch (ConflictException expectedForLoser) {
                                    captureConflict.incrementAndGet();
                                } catch (Throwable t) {
                                    if (t instanceof InterruptedException) {
                                        Thread.currentThread().interrupt();
                                    }
                                    unexpected.add(t);
                                }
                            }));
            futures.add(
                    executor.submit(
                            () -> {
                                ready.countDown();
                                try {
                                    startGate.await();
                                    walletService.release(holdId);
                                    releaseOk.incrementAndGet();
                                } catch (ConflictException expectedForLoser) {
                                    releaseConflict.incrementAndGet();
                                } catch (Throwable t) {
                                    if (t instanceof InterruptedException) {
                                        Thread.currentThread().interrupt();
                                    }
                                    unexpected.add(t);
                                }
                            }));
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(unexpected).isEmpty();
        assertThat(captureOk.get() + releaseOk.get()).isEqualTo(1);
        assertThat(captureConflict.get() + releaseConflict.get()).isEqualTo(1);

        WalletBalance balance = walletService.balanceOf(walletId);
        assertThat(balance.held()).isEqualTo(Money.zero());

        Integer terminalLedgerRows =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM accounts.ledger_entry WHERE hold_id = ?"
                                + " AND type IN ('CAPTURE', 'HOLD_RELEASE')",
                        Integer.class,
                        holdId);
        assertThat(terminalLedgerRows).isEqualTo(1);

        String holdStatus =
                jdbcTemplate.queryForObject(
                        "SELECT status FROM accounts.hold WHERE id = ?", String.class, holdId);
        if ("CAPTURED".equals(holdStatus)) {
            assertThat(captureOk.get()).isEqualTo(1);
            assertThat(balance.available()).isEqualTo(Money.of("300.00"));
        } else {
            assertThat(holdStatus).isEqualTo("RELEASED");
            assertThat(releaseOk.get()).isEqualTo(1);
            assertThat(balance.available()).isEqualTo(Money.of("400.00"));
        }
    }
}
