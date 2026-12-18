package com.paylink.accounts.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code accounts} module ({@code paylink.accounts.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.accounts")
public record AccountsProperties(
        @NotNull @DecimalMin("0.01") BigDecimal topUpMin,
        @NotNull @DecimalMin("0.01") BigDecimal topUpMax,
        @NotNull @Valid SimulatedCard simulatedCard,
        @Min(1) int maxPageSize,
        @NotNull @Valid Demo demo) {

    /** Simulated card used for top-ups (plan E9): listed amounts are declined. */
    public record SimulatedCard(@NotNull List<@NotNull BigDecimal> declinedAmounts) {}

    /**
     * Demo data seeded at startup (plan E5/E6); disable with {@code PAYLINK_DEMO_ENABLED=false}.
     */
    public record Demo(
            boolean enabled,
            @NotBlank String password,
            @NotNull @DecimalMin("0.00") BigDecimal openingBalance,
            @NotNull @DecimalMin("0.00") BigDecimal agentOpeningBalance,
            @NotEmpty List<@Valid DemoUser> users) {}

    /**
     * One configured demo login. Only the field its role needs is set: {@code phone}+{@code email}
     * for the customer, {@code email} for staff, {@code terminalCode} for the agent.
     */
    public record DemoUser(
            @NotBlank String username,
            @NotBlank @Pattern(regexp = "CUSTOMER|AGENT|SUPPORT|ADMIN") String role,
            @NotBlank String displayName,
            @NotNull UUID subjectId,
            String phone,
            String email,
            String terminalCode) {}
}
