package com.paylink.shared.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for demo HTTP Basic users.
 *
 * <p>Member A replaces in-memory demo users with database-backed users and BCrypt in FR-1.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.security")
public record SecurityProperties(@NotEmpty List<@Valid DemoUser> demoUsers) {

    public record DemoUser(
            @NotBlank String username,
            @NotBlank String password,
            @NotBlank String role,
            @NotBlank String displayName,
            @NotNull UUID subjectId) {}
}
