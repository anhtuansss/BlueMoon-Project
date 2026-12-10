package com.bluemoon.service;

import com.bluemoon.dto.report.*;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;

/**
 * Service Tra cứu và thống kê tài chính (Module F07 - Long).
 * Chỉ đọc/tổng hợp, không sửa dữ liệu F03/F05/F06.
 */
public interface ReportService {

    DashboardReportResponse getDashboardReport(UserPrincipal viewer, String feePeriod);

    MandatoryFeeSummaryReportResponse getMandatoryFeeSummary(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            Long campaignId,
            Long apartmentId,
            String campaignStatus
    );

    /** Dữ liệu xuất file, cùng bộ lọc với {@link #getMandatoryFeeSummary}. */
    FeeReportExportData getFeeReportExportData(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            String campaignStatus
    );

    PageResponse<FeeObligationReportItemDto> getMandatoryFeeObligations(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            Long campaignId,
            Long apartmentId,
            String paymentStatus,
            String keyword,
            int page,
            int size
    );

    PageResponse<PaymentReportItemDto> getPaymentsReport(
            UserPrincipal viewer,
            Long apartmentId,
            Long campaignId,
            Long feeTypeId,
            String feePeriod,
            Long donationCampaignId,
            String paymentType,
            String paymentMethod,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    );

    DonationSummaryReportResponse getDonationSummary(
            UserPrincipal viewer,
            String status,
            Long donationCampaignId
    );

    PageResponse<PaymentReportItemDto> getDonationCampaignPayments(
            UserPrincipal viewer,
            Long donationCampaignId,
            Long apartmentId,
            String paymentMethod,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    );

    MyFinancialSummaryResponse getMyFinancialSummary(UserPrincipal viewer, Long requestedApartmentId);

    PageResponse<FeeObligationReportItemDto> getMyFeeObligations(
            UserPrincipal viewer,
            Long requestedApartmentId,
            String feePeriod,
            Long feeTypeId,
            String paymentStatus,
            int page,
            int size
    );

    PageResponse<PaymentReportItemDto> getMyPayments(
            UserPrincipal viewer,
            Long requestedApartmentId,
            String paymentType,
            String paymentMethod,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    );

    PageResponse<PaymentReportItemDto> getMyDonations(
            UserPrincipal viewer,
            Long requestedApartmentId,
            Long donationCampaignId,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    );
}
