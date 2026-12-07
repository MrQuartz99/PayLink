package com.paylink.integration.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code integration} module ({@code paylink.integration.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.integration")
public record IntegrationProperties(
        @NotNull Duration billerTimeout, @NotEmpty Map<String, @Valid BillerEndpoint> billers) {

    public record BillerEndpoint(@NotBlank String baseUrl, String callbackSecret) {}
}
