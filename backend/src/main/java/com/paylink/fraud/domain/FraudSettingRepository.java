package com.paylink.fraud.domain;

import java.util.Map;

/** Domain outbound port (plain Java) for reading runtime fraud settings keyed by setting name. */
public interface FraudSettingRepository {

    Map<String, String> findAllSettings();
}
