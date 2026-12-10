package com.paylink.shared.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * Authenticated user projection exposed to modules without coupling them to Spring Security types.
 * DB-backed logins carry a {@link PayLinkUser} principal (plan E4).
 */
public record CurrentUser(String username, String displayName, String role, UUID subjectId) {

    public static CurrentUser from(Authentication authentication) {
        if (authentication.getPrincipal() instanceof PayLinkUser user) {
            return new CurrentUser(
                    user.username(), user.displayName(), user.role(), user.subjectId());
        }
        // Fallback for token/mock principals without a PayLinkUser (e.g. tests): derive what we
        // can from the authentication itself.
        String username = authentication.getName();
        return new CurrentUser(
                username,
                username,
                extractRole(authentication),
                UUID.nameUUIDFromBytes(username.getBytes(StandardCharsets.UTF_8)));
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
