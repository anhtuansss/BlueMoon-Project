package com.bluemoon.controller;

import com.bluemoon.dto.fee.*;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.FeeCampaignService;
import com.bluemoon.service.FeeObligationQueryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller cho Quản lý đợt thu phí và nghĩa vụ phí bắt buộc (Module F05 - Long).
 */
@RestController
@RequestMapping("/api/v1")
public class FeeCampaignController {

    private final FeeCampaignService feeCampaignService;
    private final FeeObligationQueryService feeObligationQueryService;

    public FeeCampaignController(FeeCampaignService feeCampaignService,
                                 FeeObligationQueryService feeObligationQueryService) {
        this.feeCampaignService = feeCampaignService;
        this.feeObligationQueryService = feeObligationQueryService;
    }

    @PostMapping("/fee-campaigns/preview")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<FeeCampaignPreviewResponse>> previewFeeCampaign(
            @Valid @RequestBody FeeCampaignPreviewRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        FeeCampaignPreviewResponse preview = feeCampaignService.previewCampaign(request, viewer, page, size);
        return ResponseEntity.ok(ApiResponse.success(preview));
    }

    @PostMapping("/fee-campaigns")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<FeeCampaignResponse>> createFeeCampaign(
            @Valid @RequestBody CreateFeeCampaignRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        Long accountId = userPrincipal != null ? userPrincipal.getId() : 1L;
        FeeCampaignResponse created = feeCampaignService.createCampaign(request, accountId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @GetMapping("/fee-campaigns")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<List<FeeCampaignResponse>>> getFeeCampaigns() {
        List<FeeCampaignResponse> campaigns = feeCampaignService.getCampaigns();
        return ResponseEntity.ok(ApiResponse.success(campaigns));
    }

    @GetMapping("/fee-obligations")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<List<FeeObligationDto>>> getFeeObligations(
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) Long apartmentId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        List<FeeObligationDto> obligations = feeObligationQueryService.getObligationsForViewer(viewer, campaignId, apartmentId);
        return ResponseEntity.ok(ApiResponse.success(obligations));
    }
}
