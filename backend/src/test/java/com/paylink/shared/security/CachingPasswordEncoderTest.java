package com.paylink.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

class CachingPasswordEncoderTest {

    @Test
    void cachesVerifiedCredentialsUntilTtlExpiresAndNeverCachesFailures() {
        PasswordEncoder real = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        AtomicInteger matchCalls = new AtomicInteger();
        PasswordEncoder countingDelegate =
                new PasswordEncoder() {
                    @Override
                    public String encode(CharSequence rawPassword) {
                        return real.encode(rawPassword);
                    }

                    @Override
                    public boolean matches(CharSequence rawPassword, String encodedPassword) {
                        matchCalls.incrementAndGet();
                        return real.matches(rawPassword, encodedPassword);
                    }
                };
        AtomicLong clockNanos = new AtomicLong(1_000_000_000L);
        CachingPasswordEncoder encoder =
                new CachingPasswordEncoder(
                        countingDelegate, Duration.ofSeconds(60), 100, clockNanos::get);

        String hash = encoder.encode("Password123!");
        assertThat(hash).startsWith("{bcrypt}");

        // First match delegates to BCrypt; second hits the cache.
        assertThat(encoder.matches("Password123!", hash)).isTrue();
        assertThat(encoder.matches("Password123!", hash)).isTrue();
        assertThat(matchCalls.get()).isEqualTo(1);

        // Wrong password always delegates and is never cached.
        assertThat(encoder.matches("WrongPassword!", hash)).isFalse();
        assertThat(encoder.matches("WrongPassword!", hash)).isFalse();
        assertThat(matchCalls.get()).isEqualTo(3);

        // Changing the stored hash invalidates the old cache entry automatically.
        String rotatedHash = encoder.encode("Password123!");
        assertThat(encoder.matches("Password123!", rotatedHash)).isTrue();
        assertThat(matchCalls.get()).isEqualTo(4);

        // After TTL expires, the next match re-verifies against the delegate.
        clockNanos.addAndGet(Duration.ofSeconds(61).toNanos());
        assertThat(encoder.matches("Password123!", rotatedHash)).isTrue();
        assertThat(matchCalls.get()).isEqualTo(5);
    }
}
