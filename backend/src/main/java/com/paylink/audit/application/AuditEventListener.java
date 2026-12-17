package com.paylink.audit.application;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.audit.AuditEntry;
import com.paylink.audit.MoneyMoved;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Turns every {@link MoneyMoved} and {@link AdminActionPerformed} event into exactly one audit row
 * (plan F2 to F4). Both methods are plain synchronous {@code @EventListener}s (not transactional or
 * async listeners), so they run inside the publisher's transaction: if the audit insert fails, the
 * money movement or admin change that published the event rolls back with it. That is what
 * guarantees NFR-5, 100% of committed ledger rows have an audit row.
 */
@Component
public class AuditEventListener {

    private final AuditWriter writer;

    public AuditEventListener(AuditWriter writer) {
        this.writer = writer;
    }

    /** One audit row per ledger entry (plan F3): actor from the event, role from the context. */
    @EventListener
    void onMoneyMoved(MoneyMoved event) {
        String actor = event.actor() == null || event.actor().isBlank() ? "system" : event.actor();
        AuditEntry entry =
                new AuditEntry(
                        actor,
                        actorRole(actor),
                        "MONEY_" + event.entryType(),
                        "WALLET",
                        event.walletId().toString(),
                        event.reference(),
                        event.occurredAt());
        writer.write(entry, event.amount());
    }

    /** Admin/support actions already carry who, what and why (plan F4); {@code amount} is null. */
    @EventListener
    void onAdminActionPerformed(AdminActionPerformed event) {
        AuditEntry entry =
                new AuditEntry(
                        event.actor(),
                        event.actorRole(),
                        event.action(),
                        event.entityType(),
                        event.entityId(),
                        event.reason(),
                        event.occurredAt());
        writer.write(entry, null);
    }

    /**
     * Role for a money row (plan F3, deliberately not {@code CurrentUser.from}, which falls back to
     * CUSTOMER): {@code SYSTEM} when the event actor is {@code system} (accounts' {@code
     * CurrentActor} returns lowercase {@code system} for anonymous/missing auth: biller callbacks
     * and scheduled retries), otherwise the first {@code ROLE_} authority of the current thread
     * with the prefix stripped, and {@code SYSTEM} if there is none.
     */
    private String actorRole(String actor) {
        if ("system".equals(actor)) {
            return "SYSTEM";
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return "SYSTEM";
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElse("SYSTEM");
    }
}
