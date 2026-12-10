package com.bluemoon.dto.fee;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Snapshot nghĩa vụ phí hợp lệ có thể thanh toán, do F05 cung cấp nội bộ cho F06.
 */
public class PayableObligationSnapshot {
    private Long obligationId;
    private Long campaignId;
    private Long apartmentId;
    private Long householdId;
    private BigDecimal amountDue;
    private LocalDate dueDate;
    private String paymentStatus;

    public PayableObligationSnapshot() {}

    public PayableObligationSnapshot(Long obligationId,
                                     Long campaignId,
                                     Long apartmentId,
                                     BigDecimal amountDue,
                                     LocalDate dueDate,
                                     String paymentStatus) {
        this.obligationId = obligationId;
        this.campaignId = campaignId;
        this.apartmentId = apartmentId;
        this.amountDue = amountDue;
        this.dueDate = dueDate;
        this.paymentStatus = paymentStatus;
    }

    public Long getObligationId() { return obligationId; }
    public void setObligationId(Long obligationId) { this.obligationId = obligationId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public Long getHouseholdId() { return householdId; }
    public void setHouseholdId(Long householdId) { this.householdId = householdId; }

    public Long getApartmentId() { return apartmentId; }
    public void setApartmentId(Long apartmentId) { this.apartmentId = apartmentId; }

    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }
}
