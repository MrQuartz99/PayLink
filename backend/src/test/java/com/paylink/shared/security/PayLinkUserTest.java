package com.paylink.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PayLinkUserTest {

    @Test
    void toStringDoesNotLeakThePasswordHash() {
        PayLinkUser user =
                new PayLinkUser(
                        UUID.randomUUID(),
                        "customer",
                        "{bcrypt}$2a$10$SECRET-HASH",
                        "CUSTOMER",
                        "Nadia Hassan");

        assertThat(user.toString()).contains("customer");
        assertThat(user.toString()).doesNotContain("SECRET-HASH");
        assertThat(user.toString()).doesNotContain("{bcrypt}");
    }
}
