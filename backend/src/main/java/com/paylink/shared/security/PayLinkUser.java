package com.paylink.shared.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * The authenticated principal for DB-backed users (plan E4). {@code subjectId} is the customer,
 * agent or staff id behind the login; {@code role} is CUSTOMER, AGENT, SUPPORT or ADMIN.
 */
public record PayLinkUser(
        UUID subjectId, String username, String passwordHash, String role, String displayName)
        implements UserDetails {

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    /** The record default would include the password hash; never let it reach a log line. */
    @Override
    public String toString() {
        return "PayLinkUser[subjectId="
                + subjectId
                + ", username="
                + username
                + ", role="
                + role
                + ", displayName="
                + displayName
                + "]";
    }
}
