package com.paylink.reconciliation.persistence;

import com.paylink.reconciliation.ReportStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** JPA entity mapping {@code reconciliation.reconciliation_report}. */
@Entity
@Table(schema = "reconciliation", name = "reconciliation_report")
public class ReconciliationReportEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "biller_code", nullable = false, length = 64)
    private String billerCode;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "total_settlement_records", nullable = false)
    private int totalSettlementRecords;

    @Column(name = "total_paylink_records", nullable = false)
    private int totalPaylinkRecords;

    @Column(name = "matched_count", nullable = false)
    private int matchedCount;

    @Column(name = "mismatch_count", nullable = false)
    private int mismatchCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ReportStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(
            mappedBy = "report",
            fetch = FetchType.LAZY,
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<ReconciliationDifferenceEntity> differences = new ArrayList<>();

    protected ReconciliationReportEntity() {}

    public ReconciliationReportEntity(
            UUID id,
            String billerCode,
            LocalDate businessDate,
            String fileName,
            int totalSettlementRecords,
            int totalPaylinkRecords,
            int matchedCount,
            int mismatchCount,
            ReportStatus status,
            Instant createdAt) {
        this.id = id;
        this.billerCode = billerCode;
        this.businessDate = businessDate;
        this.fileName = fileName;
        this.totalSettlementRecords = totalSettlementRecords;
        this.totalPaylinkRecords = totalPaylinkRecords;
        this.matchedCount = matchedCount;
        this.mismatchCount = mismatchCount;
        this.status = status;
        this.createdAt = createdAt;
    }

    public void addDifference(ReconciliationDifferenceEntity difference) {
        differences.add(difference);
        difference.setReport(this);
    }

    public UUID getId() {
        return id;
    }

    public String getBillerCode() {
        return billerCode;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public String getFileName() {
        return fileName;
    }

    public int getTotalSettlementRecords() {
        return totalSettlementRecords;
    }

    public int getTotalPaylinkRecords() {
        return totalPaylinkRecords;
    }

    public int getMatchedCount() {
        return matchedCount;
    }

    public int getMismatchCount() {
        return mismatchCount;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<ReconciliationDifferenceEntity> getDifferences() {
        return differences;
    }
}
