package com.paylink.shared.security;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

/**
 * Stateless HTTP Basic security configuration with URL-prefix role enforcement and RFC 9457 {@code
 * ProblemDetail} responses for 401 and 403.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(SecurityProperties.class)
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

    @Bean
    public UserDetailsService userDetailsService(SecurityProperties properties) {
        // Member A replaces in-memory {noop} demo users with DB-backed users and BCrypt in FR-1.
        List<UserDetails> users =
                properties.demoUsers().stream()
                        .map(
                                u ->
                                        User.withUsername(u.username())
                                                .password("{noop}" + u.password())
                                                .roles(u.role())
                                                .build())
                        .toList();
        return new InMemoryUserDetailsManager(users);
    }
}
