package com.paylink.shared.security;

import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

/**
 * Stateless HTTP Basic security configuration with URL-prefix role enforcement and RFC 9457 {@code
 * ProblemDetail} responses for 401 and 403.
 *
 * <p>Users are loaded from the database by the module's {@code UserDetailsService} bean (plan E4);
 * this class only declares the password encoder and the URL rules.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public ProblemAuthenticationEntryPoint problemAuthenticationEntryPoint(
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        return new ProblemAuthenticationEntryPoint(
                objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    public ProblemAccessDeniedHandler problemAccessDeniedHandler(
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        return new ProblemAccessDeniedHandler(
                objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    /**
     * Delegating encoder (plan E3): new hashes are stored as {@code {bcrypt}$2a$10$...}, and the
     * {@code {id}} prefix lets a future algorithm change without a data migration. Wrapped in a
     * bounded verified-credential cache so stateless HTTP Basic sustains NFR-2 (100 req/s) without
     * re-running BCrypt on every request.
     */
    @Bean
    public PasswordEncoder passwordEncoder(
            @Value("${paylink.security.password-cache-ttl:PT5M}") Duration cacheTtl,
            @Value("${paylink.security.password-cache-max-entries:10000}") int maxEntries) {
        return new CachingPasswordEncoder(
                PasswordEncoderFactories.createDelegatingPasswordEncoder(), cacheTtl, maxEntries);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ProblemAuthenticationEntryPoint authenticationEntryPoint,
            ProblemAccessDeniedHandler accessDeniedHandler)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(basic -> basic.authenticationEntryPoint(authenticationEntryPoint))
                .exceptionHandling(
                        ex ->
                                ex.authenticationEntryPoint(authenticationEntryPoint)
                                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(
                                                "/actuator/health/**",
                                                "/v3/api-docs/**",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html")
                                        .permitAll()
                                        .requestMatchers(HttpMethod.POST, "/api/v1/customers")
                                        .permitAll()
                                        .requestMatchers("/api/v1/callbacks/**")
                                        .permitAll()
                                        // Customers may be verified by admin OR support (E13,
                                        // requirements decision 1): this must come before the
                                        // general /admin/** ADMIN-only rule below.
                                        .requestMatchers("/api/v1/admin/customers/**")
                                        .hasAnyRole("SUPPORT", "ADMIN")
                                        // Wallet screens are customer-only in this issue (E14).
                                        .requestMatchers("/api/v1/wallets/**")
                                        .hasRole("CUSTOMER")
                                        // Customer notification inbox (FR-22, FR-23).
                                        .requestMatchers("/api/v1/notifications/**")
                                        .hasRole("CUSTOMER")
                                        .requestMatchers("/api/v1/admin/**")
                                        .hasRole("ADMIN")
                                        .requestMatchers("/api/v1/support/**")
                                        .hasAnyRole("SUPPORT", "ADMIN")
                                        .requestMatchers("/api/v1/agent/**")
                                        .hasRole("AGENT")
                                        .requestMatchers("/api/v1/**")
                                        .authenticated()
                                        .anyRequest()
                                        .denyAll())
                .build();
    }
}
