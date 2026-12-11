package com.bluemoon.controller;

import com.bluemoon.dto.fee.*;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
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
 * Controller cho Quản lý đợt thu phí và nghĩa vụ phí bắt buộc (Module F05 - Long - W1-11 & W1-12).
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
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        FeeCampaignResponse created = feeCampaignService.createCampaign(request, viewer);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @GetMapping("/fee-campaigns")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<FeeCampaignResponse>>> getFeeCampaigns(
            @RequestParam(required = false) Long feeTypeId,
            @RequestParam(required = false) String feePeriod,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        PageResponse<FeeCampaignResponse> campaigns = feeCampaignService.getCampaignsForViewer(
                viewer, feeTypeId, feePeriod, status, page, size);
        return ResponseEntity.ok(ApiResponse.success(campaigns));
    }

    @GetMapping("/fee-campaigns/{campaignId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<FeeCampaignResponse>> getFeeCampaignById(
            @PathVariable Long campaignId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(feeCampaignService.getCampaignById(viewer, campaignId)));
    }

    @PatchMapping("/fee-campaigns/{campaignId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<FeeCampaignResponse>> updateFeeCampaign(
            @PathVariable Long campaignId,
            @Valid @RequestBody UpdateFeeCampaignRequest request
    ) {
        FeeCampaignResponse updated = feeCampaignService.updateCampaign(campaignId, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật thông tin đợt thu thành công", updated));
    }

    @PostMapping("/fee-campaigns/{campaignId}/cancel")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<FeeCampaignResponse>> cancelFeeCampaign(
            @PathVariable Long campaignId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        Long accountId = viewer != null ? viewer.getAccountId() : 1L;
        FeeCampaignResponse cancelled = feeCampaignService.cancelCampaign(campaignId, accountId);
        return ResponseEntity.ok(ApiResponse.success("Đã hủy đợt thu phí thành công", cancelled));
    }

    @GetMapping("/fee-obligations")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<FeeObligationDto>>> getFeeObligations(
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        PageResponse<FeeObligationDto> obligations = feeObligationQueryService.getObligationsPageForViewer(
                viewer, campaignId, apartmentId, paymentStatus, page, size);
        return ResponseEntity.ok(ApiResponse.success(obligations));
    }

    @GetMapping("/fee-obligations/{obligationId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<FeeObligationDto>> getFeeObligationById(
            @PathVariable Long obligationId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(feeObligationQueryService.getObligationById(viewer, obligationId)));
    }

    @PatchMapping("/fee-obligations/{obligationId}/amount")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<FeeObligationDto>> adjustFeeObligationAmount(
            @PathVariable Long obligationId,
            @Valid @RequestBody AdjustObligationAmountRequest request,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        FeeObligationDto adjusted = feeObligationQueryService.adjustAmount(obligationId, request, viewer.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Đã điều chỉnh số tiền nghĩa vụ phí", adjusted));
    }

    @GetMapping("/fee-obligations/{obligationId}/history")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<List<FeeObligationHistoryDto>>> getFeeObligationHistory(
            @PathVariable Long obligationId
    ) {
        return ResponseEntity.ok(ApiResponse.success(feeObligationQueryService.getHistory(obligationId)));
    }
}
