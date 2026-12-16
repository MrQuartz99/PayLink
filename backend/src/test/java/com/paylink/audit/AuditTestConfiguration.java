package com.paylink.audit;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;

/**
 * Test-only listener that bridges {@link AdminActionPerformed} events to a {@link
 * FakeAuditService}, mirroring the real audit listener owned by the audit module.
 */
@TestConfiguration(proxyBeanMethods = false)
public class AuditTestConfiguration {

    @Bean
    public FakeAuditService fakeAuditService() {
        return new FakeAuditService();
    }

    @Bean
    public AuditEventListener auditEventListener(FakeAuditService fakeAuditService) {
        return new AuditEventListener(fakeAuditService);
    }

    public static class AuditEventListener {

        private final FakeAuditService auditService;

        public AuditEventListener(FakeAuditService auditService) {
            this.auditService = auditService;
        }

        @EventListener
        public void onAdminActionPerformed(AdminActionPerformed event) {
            auditService.record(
                    new AuditEntry(
                            event.actor(),
                            event.actorRole(),
                            event.action(),
                            event.entityType(),
                            event.entityId(),
                            event.reason(),
                            event.occurredAt()));
        }
    }
}
