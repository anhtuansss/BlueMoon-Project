package com.bluemoon.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Lịch sử thay đổi nghĩa vụ phí bắt buộc (Module F05 - Long sở hữu).
 * Khớp bảng FeeObligationHistory trong BlueMoonV1_schema_revised_3.sql.
 */
@Entity
@Table(name = "FeeObligationHistory")
public class FeeObligationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long id;

    @Column(name = "obligation_id", nullable = false)
    private Long obligationId;

    @Column(name = "old_amount_due", nullable = false, precision = 16, scale = 0)
    private BigDecimal oldAmountDue;

    @Column(name = "new_amount_due", nullable = false, precision = 16, scale = 0)
    private BigDecimal newAmountDue;

    @Column(name = "old_unit_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal oldUnitPrice;

    @Column(name = "new_unit_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal newUnitPrice;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "changed_by", nullable = false)
    private Long changedByAccountId;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;

    @Column(name = "manual_resolution_note", columnDefinition = "TEXT")
    private String manualResolutionNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_status", nullable = false)
    private ResolutionStatus resolutionStatus = ResolutionStatus.NOT_REQUIRED;

    public enum ResolutionStatus {
        NOT_REQUIRED, PENDING, RESOLVED
    }

    @PrePersist
    protected void onCreate() {
        if (changedAt == null) {
            changedAt = LocalDateTime.now();
        }
        if (resolutionStatus == null) {
            resolutionStatus = ResolutionStatus.NOT_REQUIRED;
        }
    }

    public FeeObligationHistory() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getObligationId() { return obligationId; }
    public void setObligationId(Long obligationId) { this.obligationId = obligationId; }

    public BigDecimal getOldAmountDue() { return oldAmountDue; }
    public void setOldAmountDue(BigDecimal oldAmountDue) { this.oldAmountDue = oldAmountDue; }

    public BigDecimal getNewAmountDue() { return newAmountDue; }
    public void setNewAmountDue(BigDecimal newAmountDue) { this.newAmountDue = newAmountDue; }

    public BigDecimal getOldUnitPrice() { return oldUnitPrice; }
    public void setOldUnitPrice(BigDecimal oldUnitPrice) { this.oldUnitPrice = oldUnitPrice; }

    public BigDecimal getNewUnitPrice() { return newUnitPrice; }
    public void setNewUnitPrice(BigDecimal newUnitPrice) { this.newUnitPrice = newUnitPrice; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public Long getChangedByAccountId() { return changedByAccountId; }
    public void setChangedByAccountId(Long changedByAccountId) { this.changedByAccountId = changedByAccountId; }

    public LocalDateTime getChangedAt() { return changedAt; }
    public void setChangedAt(LocalDateTime changedAt) { this.changedAt = changedAt; }

    public String getManualResolutionNote() { return manualResolutionNote; }
    public void setManualResolutionNote(String manualResolutionNote) { this.manualResolutionNote = manualResolutionNote; }

    public ResolutionStatus getResolutionStatus() { return resolutionStatus; }
    public void setResolutionStatus(ResolutionStatus resolutionStatus) { this.resolutionStatus = resolutionStatus; }
}
