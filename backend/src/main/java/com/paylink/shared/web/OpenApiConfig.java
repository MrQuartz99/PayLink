package com.paylink.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI / Swagger UI configuration with HTTP Basic authentication support. */
@Configuration
public class OpenApiConfig {

    private static final String BASIC_AUTH_SCHEME = "basicAuth";

    @Bean
    public OpenAPI payLinkOpenApi() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("PayLink API")
                                .version("v1")
                                .description(
                                        "PayLink bill-payment and digital-wallet modular monolith API"))
                .addSecurityItem(new SecurityRequirement().addList(BASIC_AUTH_SCHEME))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BASIC_AUTH_SCHEME,
                                        new SecurityScheme()
                                                .name(BASIC_AUTH_SCHEME)
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("basic")));
    }
}
