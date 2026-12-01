package com.bluemoon.dto.fee;

import java.math.BigDecimal;

public class FeeTypeDto {
    private Long id;
    private String name;
    private BigDecimal defaultUnitPrice;
    private Boolean isActive;
    private String description;
    private String unit;

    public FeeTypeDto() {}

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }


    public String getName() { return name; }
    public void setName(String name) { this.name = name; }



    public BigDecimal getDefaultUnitPrice() { return defaultUnitPrice; }
    public void setDefaultUnitPrice(BigDecimal defaultUnitPrice) { this.defaultUnitPrice = defaultUnitPrice; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean active) { isActive = active; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
