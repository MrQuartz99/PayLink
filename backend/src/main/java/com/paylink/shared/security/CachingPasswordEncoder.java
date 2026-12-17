package com.paylink.shared.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Bounded, short-TTL wrapper around Spring's {@link PasswordEncoder} for stateless HTTP Basic
 * traffic (NFR-2). Passwords are still encoded with BCrypt and wrong passwords always run the full
 * delegate check; only verified {@code (encodedHash, rawPassword)} pairs are cached by their
 * SHA-256 digest (raw passwords are never stored in memory).
 */
final class CachingPasswordEncoder implements PasswordEncoder {

    private final PasswordEncoder delegate;
    private final long ttlNanos;
    private final int maxEntries;
    private final LongSupplier nanoTime;
    private final Map<String, Long> verifiedUntil = new ConcurrentHashMap<>();

    CachingPasswordEncoder(PasswordEncoder delegate, Duration ttl, int maxEntries) {
        this(delegate, ttl, maxEntries, System::nanoTime);
    }

    CachingPasswordEncoder(
            PasswordEncoder delegate, Duration ttl, int maxEntries, LongSupplier nanoTime) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.ttlNanos = ttl.toNanos();
        this.maxEntries = maxEntries;
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime must not be null");
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return delegate.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return delegate.matches(rawPassword, encodedPassword);
        }
        String cacheKey = digestKey(encodedPassword, rawPassword);
        long now = nanoTime.getAsLong();
        Long expiresAt = verifiedUntil.get(cacheKey);
        if (expiresAt != null) {
            if (expiresAt > now) {
                return true;
            }
            verifiedUntil.remove(cacheKey, expiresAt);
        }

        boolean matched = delegate.matches(rawPassword, encodedPassword);
        if (matched) {
            evictIfFull(now);
            verifiedUntil.put(cacheKey, now + ttlNanos);
        }
        return matched;
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return delegate.upgradeEncoding(encodedPassword);
    }

    private void evictIfFull(long now) {
        if (verifiedUntil.size() < maxEntries) {
            return;
        }
        verifiedUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
        if (verifiedUntil.size() >= maxEntries) {
            verifiedUntil.clear();
        }
    }

    private static String digestKey(String encodedPassword, CharSequence rawPassword) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            sha256.update(encodedPassword.getBytes(StandardCharsets.UTF_8));
            sha256.update((byte) 0);
            sha256.update(rawPassword.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sha256.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 MessageDigest unavailable", ex);
        }
    }
}
