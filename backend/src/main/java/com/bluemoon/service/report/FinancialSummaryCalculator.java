package com.bluemoon.service.report;

import com.bluemoon.dto.report.DonationCampaignSummaryDto;
import com.bluemoon.dto.report.MandatoryFeeSummaryDto;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.Payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Skeleton bộ quy tắc tính toán thống kê tài chính chuẩn cho Module F07 (Long).
 * Bám sát API_CONTRACT.md §4.4 và PROJECT_GUIDE.md §F.6:
 * - Loại trừ các đợt thu/nghĩa vụ đã CANCELLED khỏi totalDue.
 * - Loại trừ các giao dịch đã REVERSED khỏi totalCollected và donationTotalReceived.
 * - Tách biệt hoàn toàn phí bắt buộc và đóng góp tự nguyện; đóng góp không bao giờ sinh công nợ.
 */
public final class FinancialSummaryCalculator {

    private FinancialSummaryCalculator() {}

    public static MandatoryFeeSummaryDto summarizeMandatoryFees(
            List<CollectionCampaign> campaigns,
            List<FeeObligation> obligations,
            List<Payment> payments,
            LocalDate referenceDate
    ) {
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now();

        Map<Long, CollectionCampaign> campaignMap = campaigns.stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, c -> c, (a, b) -> a));

        Set<Long> cancelledCampaignIds = campaigns.stream()
                .filter(c -> c.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED)
                .map(CollectionCampaign::getId)
                .collect(Collectors.toSet());

        Set<Long> validObligationIds = obligations.stream()
                .filter(o -> o.getPaymentStatus() != FeeObligation.PaymentStatus.CANCELLED)
                .filter(o -> !cancelledCampaignIds.contains(o.getCampaignId()))
                .map(FeeObligation::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        BigDecimal totalDue = BigDecimal.ZERO;
        long paidCount = 0;
        long unpaidCount = 0;
        long overdueCount = 0;
        long cancelledCount = 0;

        for (FeeObligation ob : obligations) {
            if (ob.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED
                    || cancelledCampaignIds.contains(ob.getCampaignId())) {
                cancelledCount++;
                continue;
            }
            if (ob.getAmountDue() != null) {
                totalDue = totalDue.add(ob.getAmountDue());
            }
            CollectionCampaign camp = campaignMap.get(ob.getCampaignId());
            if (ob.getPaymentStatus() == FeeObligation.PaymentStatus.PAID) {
                paidCount++;
            } else if (ob.getPaymentStatus() == FeeObligation.PaymentStatus.OVERDUE
                    || (camp != null && camp.getDueDate() != null && today.isAfter(camp.getDueDate()))) {
                overdueCount++;
            } else {
                unpaidCount++;
            }
        }

        BigDecimal totalCollected = payments.stream()
                .filter(p -> p.getObligationId() != null && validObligationIds.contains(p.getObligationId()))
                .filter(p -> p.getPaymentStatus() == Payment.PaymentStatus.CONFIRMED)
                .map(Payment::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal outstanding = totalDue.subtract(totalCollected);

        return new MandatoryFeeSummaryDto(
                totalDue,
                totalCollected,
                outstanding,
                paidCount,
                unpaidCount,
                overdueCount,
                cancelledCount
        );
    }

    public static DonationCampaignSummaryDto summarizeDonationCampaign(
            DonationCampaign campaign,
            List<Payment> payments
    ) {
        List<Payment> validDonations = payments.stream()
                .filter(p -> p.getDonationCampaignId() != null
                        && p.getDonationCampaignId().equals(campaign.getId()))
                .filter(p -> p.getPaymentStatus() == Payment.PaymentStatus.CONFIRMED)
                .toList();

        BigDecimal donationTotalReceived = validDonations.stream()
                .map(Payment::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long participantCount = validDonations.stream()
                .map(Payment::getApartmentId)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        return new DonationCampaignSummaryDto(
                campaign.getId(),
                campaign.getTitle(),
                campaign.getTargetAmount(),
                donationTotalReceived,
                participantCount
        );
    }
}
