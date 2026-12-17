package com.paylink.audit.application;

import com.paylink.audit.persistence.AuditLogRepository;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read side of the audit log (plan F5): filtered, newest-first search over {@code audit.audit_log}
 * through the read-only repository. {@code from}/{@code to} are inclusive whole UTC days: {@code
 * from} becomes the start of that day and {@code to} the start of the next day (exclusive upper
 * bound), so both boundary days are fully included.
 */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditLogRepository auditLogRepository;
    private final AuditProperties auditProperties;

    public AuditQueryService(
            AuditLogRepository auditLogRepository, AuditProperties auditProperties) {
        this.auditLogRepository = auditLogRepository;
        this.auditProperties = auditProperties;
    }

    public Page<AuditLogInfo> search(
            String entityType,
            String entityId,
            String actor,
            String action,
            LocalDate from,
            LocalDate to,
            int page,
            int size) {
        int clampedSize = Math.min(size, auditProperties.maxPageSize());
        var fromInstant = from != null ? from.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
        var toExclusive =
                to != null ? to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant() : null;
        return auditLogRepository
                .search(
                        entityType,
                        entityId,
                        actor,
                        action,
                        fromInstant,
                        toExclusive,
                        PageRequest.of(page, clampedSize))
                .map(AuditLogInfo::from);
    }
}
