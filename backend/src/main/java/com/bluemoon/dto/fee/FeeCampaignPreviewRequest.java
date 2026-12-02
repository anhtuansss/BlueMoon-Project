package com.bluemoon.dto.fee;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public class FeeCampaignPreviewRequest {

    @NotNull(message = "feeTypeId không được để trống")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long feeTypeId;

    @NotBlank(message = "campaignName không được để trống")
    @Size(max = 150, message = "campaignName tối đa 150 ký tự")
    private String campaignName;

    @NotBlank(message = "feePeriod không được để trống")
    @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$", message = "feePeriod phải theo định dạng YYYY-MM")
    private String feePeriod;

    @NotNull(message = "collectionStartDate không được để trống")
    private LocalDate collectionStartDate;

    @NotNull(message = "dueDate không được để trống")
    private LocalDate dueDate;

    @JsonAlias("appliedUnitPrice")
    private BigDecimal customUnitPrice;

    private String description;

    @Valid
    private CampaignTargetDto target;

    public FeeCampaignPreviewRequest() {}

    public Long getFeeTypeId() { return feeTypeId; }
    public void setFeeTypeId(Long feeTypeId) { this.feeTypeId = feeTypeId; }

    public String getCampaignName() { return campaignName; }
    public void setCampaignName(String campaignName) { this.campaignName = campaignName; }

    public String getFeePeriod() { return feePeriod; }
    public void setFeePeriod(String feePeriod) { this.feePeriod = feePeriod; }

    public LocalDate getCollectionStartDate() { return collectionStartDate; }
    public void setCollectionStartDate(LocalDate collectionStartDate) { this.collectionStartDate = collectionStartDate; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public BigDecimal getCustomUnitPrice() { return customUnitPrice; }
    public void setCustomUnitPrice(BigDecimal customUnitPrice) { this.customUnitPrice = customUnitPrice; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public CampaignTargetDto getTarget() { return target; }
    public void setTarget(CampaignTargetDto target) { this.target = target; }
}
