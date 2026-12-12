package com.paylink.accounts.application;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Shared beans for the accounts module. */
@Configuration
public class AccountsConfiguration {

    /** Injected clock so time-based rules (plan E8) never call Instant.now() directly. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
