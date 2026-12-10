package com.bluemoon.controller;

import com.bluemoon.dto.report.*;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller Tra cứu và thống kê tài chính (Module F07 - Long).
 * Bám sát API_CONTRACT.md §4.4:
 * - BQT/NV truy cập /api/v1/reports/*
 * - RESIDENT truy cập /api/v1/me/* (chỉ phạm vi căn hộ hiện tại lấy từ F03)
 */
@RestController
@RequestMapping("/api/v1")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    // ==================== 1. Báo cáo toàn chung cư (BQT / NV) ====================

    @GetMapping("/reports/dashboard")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DashboardReportResponse>> getDashboardReport(
            @RequestParam(required = false) String feePeriod,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(reportService.getDashboardReport(viewer, feePeriod)));
    }

    @GetMapping("/reports/mandatory-fees/summary")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<MandatoryFeeSummaryReportResponse>> getMandatoryFeeSummary(
            @RequestParam(required = false) String feePeriod,
            @RequestParam(required = false) Long feeTypeId,
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String campaignStatus,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getMandatoryFeeSummary(viewer, feePeriod, feeTypeId, campaignId, apartmentId, campaignStatus)
        ));
    }

    @GetMapping("/reports/mandatory-fees/obligations")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PageResponse<FeeObligationReportItemDto>>> getMandatoryFeeObligations(
            @RequestParam(required = false) String feePeriod,
            @RequestParam(required = false) Long feeTypeId,
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getMandatoryFeeObligations(
                        viewer, feePeriod, feeTypeId, campaignId, apartmentId, paymentStatus, keyword, page, size
                )
        ));
    }

    @GetMapping("/reports/payments")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PageResponse<PaymentReportItemDto>>> getPaymentsReport(
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) Long feeTypeId,
            @RequestParam(required = false) String feePeriod,
            @RequestParam(required = false) Long donationCampaignId,
            @RequestParam(required = false) String paymentType,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getPaymentsReport(
                        viewer, apartmentId, campaignId, feeTypeId, feePeriod,
                        donationCampaignId, paymentType, paymentMethod, paymentStatus,
                        fromDate, toDate, page, size
                )
        ));
    }

    @GetMapping("/reports/donations/summary")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<DonationSummaryReportResponse>> getDonationSummary(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long donationCampaignId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getDonationSummary(viewer, status, donationCampaignId)
        ));
    }

    @GetMapping("/reports/donations/{id}/payments")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PageResponse<PaymentReportItemDto>>> getDonationCampaignPayments(
            @PathVariable("id") Long donationCampaignId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getDonationCampaignPayments(
                        viewer, donationCampaignId, apartmentId, paymentMethod, paymentStatus,
                        fromDate, toDate, page, size
                )
        ));
    }

    // ==================== 2. Tự tra cứu tài chính của Cư dân (RESIDENT) ====================

    @GetMapping("/me/financial-summary")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<MyFinancialSummaryResponse>> getMyFinancialSummary(
            @RequestParam(required = false) Long apartmentId,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(reportService.getMyFinancialSummary(viewer, apartmentId)));
    }

    @GetMapping("/me/fee-obligations")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<FeeObligationReportItemDto>>> getMyFeeObligations(
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String feePeriod,
            @RequestParam(required = false) Long feeTypeId,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getMyFeeObligations(viewer, apartmentId, feePeriod, feeTypeId, paymentStatus, page, size)
        ));
    }

    @GetMapping("/me/payments")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<PaymentReportItemDto>>> getMyPayments(
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String paymentType,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getMyPayments(
                        viewer, apartmentId, paymentType, paymentMethod, paymentStatus, fromDate, toDate, page, size
                )
        ));
    }

    @GetMapping("/me/donations")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<PaymentReportItemDto>>> getMyDonations(
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) Long donationCampaignId,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reportService.getMyDonations(
                        viewer, apartmentId, donationCampaignId, paymentStatus, fromDate, toDate, page, size
                )
        ));
    }
}
