package com.bluemoon.dto.fee;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class FeeObligationDto {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long campaignId;

    private String campaignTitle;
    private String feePeriod;
    private LocalDate dueDate;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long apartmentId;

    private String apartmentNumber;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long householdId;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long feeTypeId;

    private String feeTypeName;
    private BigDecimal areaSnapshot;
    private BigDecimal unitPriceSnapshot;
    private BigDecimal amountDue;
    private String paymentStatus;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;

    public FeeObligationDto() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public String getCampaignTitle() { return campaignTitle; }
    public void setCampaignTitle(String campaignTitle) { this.campaignTitle = campaignTitle; }

    public String getFeePeriod() { return feePeriod; }
    public void setFeePeriod(String feePeriod) { this.feePeriod = feePeriod; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public Long getApartmentId() { return apartmentId; }
    public void setApartmentId(Long apartmentId) { this.apartmentId = apartmentId; }

    public String getApartmentNumber() { return apartmentNumber; }
    public void setApartmentNumber(String apartmentNumber) { this.apartmentNumber = apartmentNumber; }

    public Long getHouseholdId() { return householdId; }
    public void setHouseholdId(Long householdId) { this.householdId = householdId; }

    public Long getFeeTypeId() { return feeTypeId; }
    public void setFeeTypeId(Long feeTypeId) { this.feeTypeId = feeTypeId; }

    public String getFeeTypeName() { return feeTypeName; }
    public void setFeeTypeName(String feeTypeName) { this.feeTypeName = feeTypeName; }

    public BigDecimal getAreaSnapshot() { return areaSnapshot; }
    public void setAreaSnapshot(BigDecimal areaSnapshot) { this.areaSnapshot = areaSnapshot; }

    public BigDecimal getUnitPriceSnapshot() { return unitPriceSnapshot; }
    public void setUnitPriceSnapshot(BigDecimal unitPriceSnapshot) { this.unitPriceSnapshot = unitPriceSnapshot; }

    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
