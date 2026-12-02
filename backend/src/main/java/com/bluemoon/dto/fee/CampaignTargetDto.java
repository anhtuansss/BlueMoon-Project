package com.bluemoon.dto.fee;

public class CampaignTargetDto {
    private String mode; // "ALL_ACTIVE" or "ONE_APARTMENT"
    private String apartmentId;

    public CampaignTargetDto() {}

    public CampaignTargetDto(String mode, String apartmentId) {
        this.mode = mode;
        this.apartmentId = apartmentId;
    }

    public CampaignTargetDto(String mode, Long apartmentId) {
        this.mode = mode;
        this.apartmentId = apartmentId != null ? String.valueOf(apartmentId) : null;
    }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public String getApartmentId() { return apartmentId; }
    public void setApartmentId(String apartmentId) { this.apartmentId = apartmentId; }
}
