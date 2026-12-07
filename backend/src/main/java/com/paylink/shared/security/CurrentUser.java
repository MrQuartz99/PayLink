package com.paylink.shared.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * Authenticated user projection exposed to modules without coupling them to Spring Security types.
 */
public record CurrentUser(String username, String displayName, String role, UUID subjectId) {

    public static CurrentUser from(Authentication authentication, SecurityProperties properties) {
        String username = authentication.getName();
        return properties.demoUsers().stream()
                .filter(u -> u.username().equals(username))
                .findFirst()
                .map(u -> new CurrentUser(u.username(), u.displayName(), u.role(), u.subjectId()))
                .orElseGet(
                        () ->
                                new CurrentUser(
                                        username,
                                        username,
                                        extractRole(authentication),
                                        UUID.nameUUIDFromBytes(
                                                username.getBytes(StandardCharsets.UTF_8))));
    }

    private static String extractRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElse("CUSTOMER");
    }
}
