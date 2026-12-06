package com.bluemoon.dto.fee;

import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request cập nhật thông tin cho phép của đợt thu phí bắt buộc (PATCH /api/v1/fee-campaigns/{campaignId}).
 * Theo API_CONTRACT.md: chỉ cho phép sửa campaignName, dueDate, description;
 * nghiêm cấm sửa feeTypeId, feePeriod, appliedUnitPrice, collectionStartDate, target hay các trường snapshot.
 */
public class UpdateFeeCampaignRequest {

    @Size(max = 150, message = "campaignName tối đa 150 ký tự")
    private String campaignName;

    private LocalDate dueDate;
    private String description;

    // Các trường bất biến: bắt lại để trả lỗi rõ ràng nếu client cố tình gửi lên để sửa
    private Object feeTypeId;
    private Object feePeriod;
    private BigDecimal appliedUnitPrice;
    private BigDecimal customUnitPrice;
    private LocalDate collectionStartDate;
    private Object target;
    private BigDecimal areaSnapshot;
    private BigDecimal unitPriceSnapshot;
    private BigDecimal amountDue;

    public UpdateFeeCampaignRequest() {}

    public boolean hasImmutableFieldAttempt() {
        return feeTypeId != null
                || feePeriod != null
                || appliedUnitPrice != null
                || customUnitPrice != null
                || collectionStartDate != null
                || target != null
                || areaSnapshot != null
                || unitPriceSnapshot != null
                || amountDue != null;
    }

    public String getCampaignName() { return campaignName; }
    public void setCampaignName(String campaignName) { this.campaignName = campaignName; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Object getFeeTypeId() { return feeTypeId; }
    public void setFeeTypeId(Object feeTypeId) { this.feeTypeId = feeTypeId; }

    public Object getFeePeriod() { return feePeriod; }
    public void setFeePeriod(Object feePeriod) { this.feePeriod = feePeriod; }

    public BigDecimal getAppliedUnitPrice() { return appliedUnitPrice; }
    public void setAppliedUnitPrice(BigDecimal appliedUnitPrice) { this.appliedUnitPrice = appliedUnitPrice; }

    public BigDecimal getCustomUnitPrice() { return customUnitPrice; }
    public void setCustomUnitPrice(BigDecimal customUnitPrice) { this.customUnitPrice = customUnitPrice; }

    public LocalDate getCollectionStartDate() { return collectionStartDate; }
    public void setCollectionStartDate(LocalDate collectionStartDate) { this.collectionStartDate = collectionStartDate; }

    public Object getTarget() { return target; }
    public void setTarget(Object target) { this.target = target; }

    public BigDecimal getAreaSnapshot() { return areaSnapshot; }
    public void setAreaSnapshot(BigDecimal areaSnapshot) { this.areaSnapshot = areaSnapshot; }

    public BigDecimal getUnitPriceSnapshot() { return unitPriceSnapshot; }
    public void setUnitPriceSnapshot(BigDecimal unitPriceSnapshot) { this.unitPriceSnapshot = unitPriceSnapshot; }

    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }
}
