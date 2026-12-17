package com.paylink.fraud;

import com.paylink.fraud.domain.FraudSettingRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory fake for {@link FraudSettingRepository} shared by runtime fraud tests. */
public class InMemoryFraudSettingRepository implements FraudSettingRepository {

    private final Map<String, String> settings = new ConcurrentHashMap<>();
    private volatile Instant lastUpdatedAt;

    @Override
    public Map<String, String> findAllSettings() {
        return Map.copyOf(settings);
    }

    @Override
    public void saveSettings(Map<String, String> values, Instant updatedAt) {
        settings.putAll(new LinkedHashMap<>(values));
        lastUpdatedAt = updatedAt;
    }

    public Instant lastUpdatedAt() {
        return lastUpdatedAt;
    }

    public void clear() {
        settings.clear();
        lastUpdatedAt = null;
    }
}
