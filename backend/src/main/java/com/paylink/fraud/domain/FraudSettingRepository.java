package com.paylink.fraud.domain;

import java.time.Instant;
import java.util.Map;

/** Domain outbound port (plain Java) for reading and writing runtime fraud settings. */
public interface FraudSettingRepository {

    Map<String, String> findAllSettings();

    void saveSettings(Map<String, String> settings, Instant updatedAt);
}
