package com.paylink.accounts.application;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Who is moving money, for {@code MoneyMoved.actor} (plan D9): the authenticated username when
 * there is one, otherwise {@code "system"} (background jobs, tests, startup seeding).
 */
@Component
class CurrentActor {

    String current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return "system";
        }
        return authentication.getName();
    }
}
