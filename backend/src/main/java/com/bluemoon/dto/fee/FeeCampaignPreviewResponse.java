package com.bluemoon.dto.fee;

import java.math.BigDecimal;
import java.util.List;

public class FeeCampaignPreviewResponse {
    private BigDecimal appliedUnitPrice;
    private Integer apartmentCount;
    private BigDecimal totalAmount;
    private List<FeeObligationPreviewItemDto> items;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;

    public FeeCampaignPreviewResponse() {}

    public FeeCampaignPreviewResponse(BigDecimal appliedUnitPrice,
                                      Integer apartmentCount,
                                      BigDecimal totalAmount,
                                      List<FeeObligationPreviewItemDto> items) {
        this(appliedUnitPrice, apartmentCount, totalAmount, items, 0,
                items != null && !items.isEmpty() ? items.size() : 50,
                apartmentCount != null ? apartmentCount : 0L,
                apartmentCount != null && apartmentCount > 0 ? 1 : 0);
    }

    public FeeCampaignPreviewResponse(BigDecimal appliedUnitPrice,
                                      Integer apartmentCount,
                                      BigDecimal totalAmount,
                                      List<FeeObligationPreviewItemDto> items,
                                      int page,
                                      int size,
                                      long totalElements,
                                      int totalPages) {
        this.appliedUnitPrice = appliedUnitPrice;
        this.apartmentCount = apartmentCount;
        this.totalAmount = totalAmount;
        this.items = items;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
    }

    public BigDecimal getAppliedUnitPrice() { return appliedUnitPrice; }
    public void setAppliedUnitPrice(BigDecimal appliedUnitPrice) { this.appliedUnitPrice = appliedUnitPrice; }

    public Integer getApartmentCount() { return apartmentCount; }
    public void setApartmentCount(Integer apartmentCount) { this.apartmentCount = apartmentCount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public List<FeeObligationPreviewItemDto> getItems() { return items; }
    public void setItems(List<FeeObligationPreviewItemDto> items) { this.items = items; }

    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }

    public int getSize() { return size; }
    public void setSize(int size) { this.size = size; }

    public long getTotalElements() { return totalElements; }
    public void setTotalElements(long totalElements) { this.totalElements = totalElements; }

    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }
}
