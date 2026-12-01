package com.bluemoon.dto.fee;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public class UpdateDonationCampaignRequest {

    @Size(max = 150, message = "campaignName tối đa 150 ký tự")
    private String campaignName;

    private String description;
    private LocalDate startDate;
    private LocalDate endDate;

    @DecimalMin(value = "0", message = "targetAmount phải lớn hơn hoặc bằng 0")
    private BigDecimal targetAmount;

    public UpdateDonationCampaignRequest() {}

    public String getCampaignName() { return campaignName; }
    public void setCampaignName(String campaignName) { this.campaignName = campaignName; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public BigDecimal getTargetAmount() { return targetAmount; }
    public void setTargetAmount(BigDecimal targetAmount) { this.targetAmount = targetAmount; }
}
