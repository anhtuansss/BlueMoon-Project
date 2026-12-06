package com.bluemoon.controller;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.DonationCampaignService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý Chiến dịch đóng góp tự nguyện (Module F05 - Long - W1-13).
 * Tuân thủ API_CONTRACT.md §4.2: không sinh công nợ (FeeObligation).
 */
@RestController
@RequestMapping("/api/v1/donation-campaigns")
public class DonationCampaignController {

    private final DonationCampaignService donationCampaignService;

    public DonationCampaignController(DonationCampaignService donationCampaignService) {
        this.donationCampaignService = donationCampaignService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> createDonationCampaign(
            @Valid @RequestBody CreateDonationCampaignRequest request,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        Long accountId = viewer != null ? viewer.getAccountId() : 1L;
        DonationCampaignResponse created = donationCampaignService.createCampaign(request, accountId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<DonationCampaignResponse>>> getDonationCampaigns(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        PageResponse<DonationCampaignResponse> response =
                donationCampaignService.getCampaignsPage(viewer, status, page, size);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> getDonationCampaignById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(donationCampaignService.getCampaignById(viewer, id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> updateDonationCampaign(
            @PathVariable Long id,
            @Valid @RequestBody UpdateDonationCampaignRequest request
    ) {
        DonationCampaignResponse updated = donationCampaignService.updateCampaign(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật đợt đóng góp thành công", updated));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> activateDonationCampaign(@PathVariable Long id) {
        DonationCampaignResponse activated = donationCampaignService.activateCampaign(id);
        return ResponseEntity.ok(ApiResponse.success("Đã kích hoạt đợt đóng góp", activated));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> closeDonationCampaign(@PathVariable Long id) {
        DonationCampaignResponse closed = donationCampaignService.closeCampaign(id);
        return ResponseEntity.ok(ApiResponse.success("Đã đóng đợt đóng góp", closed));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationCampaignResponse>> cancelDonationCampaign(@PathVariable Long id) {
        DonationCampaignResponse cancelled = donationCampaignService.cancelCampaign(id);
        return ResponseEntity.ok(ApiResponse.success("Đã hủy đợt đóng góp", cancelled));
    }
}
