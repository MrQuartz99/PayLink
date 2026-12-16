package com.paylink.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RetryTaskTest {

    private static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");
    private static final List<Duration> DELAYS =
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));

    @Test
    void schedulesAttemptsAtOneFiveAndFifteenMinutesThenExhausts() {
        UUID paymentId = UUID.randomUUID();

        RetryTask attempt1 = RetryTask.scheduleFirst(paymentId, "PAY-1", "ELECTROCO", DELAYS, T0);
        assertThat(attempt1.attempt()).isEqualTo(1);
        assertThat(attempt1.status()).isEqualTo(RetryTaskStatus.PENDING);
        assertThat(attempt1.runAt()).isEqualTo(T0.plus(Duration.ofMinutes(1)));
        assertThat(attempt1.isDue(T0.plusSeconds(59))).isFalse();
        assertThat(attempt1.isDue(T0.plus(Duration.ofMinutes(1)))).isTrue();

        Instant t1 = T0.plus(Duration.ofMinutes(1));
        Optional<RetryTask> maybeAttempt2 = attempt1.advanceAfterNoAnswer(DELAYS, t1);
        assertThat(attempt1.status()).isEqualTo(RetryTaskStatus.DONE);
        assertThat(maybeAttempt2).isPresent();

        RetryTask attempt2 = maybeAttempt2.get();
        assertThat(attempt2.attempt()).isEqualTo(2);
        assertThat(attempt2.runAt()).isEqualTo(t1.plus(Duration.ofMinutes(5)));

        Instant t2 = t1.plus(Duration.ofMinutes(5));
        Optional<RetryTask> maybeAttempt3 = attempt2.advanceAfterNoAnswer(DELAYS, t2);
        assertThat(attempt2.status()).isEqualTo(RetryTaskStatus.DONE);
        assertThat(maybeAttempt3).isPresent();

        RetryTask attempt3 = maybeAttempt3.get();
        assertThat(attempt3.attempt()).isEqualTo(3);
        assertThat(attempt3.runAt()).isEqualTo(t2.plus(Duration.ofMinutes(15)));

        Instant t3 = t2.plus(Duration.ofMinutes(15));
        Optional<RetryTask> maybeAttempt4 = attempt3.advanceAfterNoAnswer(DELAYS, t3);
        assertThat(maybeAttempt4).isEmpty();
        assertThat(attempt3.status()).isEqualTo(RetryTaskStatus.EXHAUSTED);
    }

    @Test
    void supportsDoneCancellationAndRejectsEmptyDelays() {
        UUID paymentId = UUID.randomUUID();
        RetryTask task = RetryTask.scheduleFirst(paymentId, "PAY-2", "AQUACO", DELAYS, T0);
        task.markCancelled(T0.plusSeconds(10));
        assertThat(task.status()).isEqualTo(RetryTaskStatus.CANCELLED);
        assertThat(task.isDue(T0.plus(Duration.ofMinutes(5)))).isFalse();

        RetryTask task2 = RetryTask.scheduleFirst(paymentId, "PAY-3", "AQUACO", DELAYS, T0);
        task2.markDone(T0.plusSeconds(10));
        assertThat(task2.status()).isEqualTo(RetryTaskStatus.DONE);

        assertThatThrownBy(
                        () ->
                                RetryTask.scheduleFirst(
                                        paymentId, "PAY-BAD", "ELECTROCO", List.of(), T0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
