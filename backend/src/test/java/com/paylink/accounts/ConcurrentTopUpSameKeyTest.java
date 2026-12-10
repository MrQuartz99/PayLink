package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.CustomerRegistration;
import com.paylink.accounts.application.TopUpService;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Five concurrent top-ups with the same idempotency key (plan E10): the wallet row lock serialises
 * them, exactly one credits, the rest replay. One TOP_UP ledger row, +500.00 once.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConcurrentTopUpSameKeyTest {

    @Autowired private TopUpService topUpService;
    @Autowired private CustomerRegistration customerRegistration;
    @Autowired private WalletService walletService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @RepeatedTest(5)
    void concurrentSameKeyTopUpsCreditExactlyOnce() throws Exception {
        String phone = String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        var registered =
                customerRegistration.register(
                        "Race User",
                        phone,
                        "race-" + UUID.randomUUID() + "@example.com",
                        "correct-horse-1");
        UUID customerId = registered.customerId();
        UUID walletId = registered.walletId();

        int threads = 5;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(
                        executor.submit(
                                () -> {
                                    ready.countDown();
                                    try {
                                        startGate.await();
                                        topUpService.topUp(
                                                customerId, "race-key-1", Money.of("500.00"));
                                        successes.incrementAndGet();
                                    } catch (Throwable t) {
                                        if (t instanceof InterruptedException) {
                                            Thread.currentThread().interrupt();
                                        }
                                        unexpected.add(t);
                                    }
                                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(unexpected).isEmpty();
        assertThat(successes.get()).isEqualTo(threads);
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.of("500.00"));
        Integer topUpRows =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM accounts.ledger_entry"
                                + " WHERE wallet_id = ? AND type = 'TOP_UP'",
                        Integer.class,
                        walletId);
        assertThat(topUpRows).isEqualTo(1);
        Integer topUpTableRows =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM accounts.top_up WHERE wallet_id = ?",
                        Integer.class,
                        walletId);
        assertThat(topUpTableRows).isEqualTo(1);
    }
}
