package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.dto.report.DonationCampaignSummaryDto;
import com.bluemoon.dto.report.MandatoryFeeSummaryDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.Payment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.report.FinancialSummaryCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DonationCampaignAndReportFormulaTest {

    @Mock DonationCampaignRepository donationCampaignRepository;
    @Mock FeeObligationRepository feeObligationRepository;

    @InjectMocks DonationCampaignServiceImpl donationService;

    @Test
    void donationLifecycleTransitionsDraftToActiveToClosedWithoutGeneratingFeeObligations() {
        CreateDonationCampaignRequest createReq = new CreateDonationCampaignRequest();
        createReq.setCampaignName("Quỹ ủng hộ đồng bào miền Trung");
        createReq.setDescription("Đóng góp tự nguyện, không bắt buộc");
        createReq.setStartDate(LocalDate.of(2026, 11, 1));
        createReq.setEndDate(LocalDate.of(2026, 11, 30));
        createReq.setTargetAmount(new BigDecimal("20000000"));

        DonationCampaign entity = new DonationCampaign();
        when(donationCampaignRepository.save(any(DonationCampaign.class))).thenAnswer(inv -> {
            DonationCampaign arg = inv.getArgument(0);
            entity.setId(5L);
            entity.setTitle(arg.getTitle());
            entity.setNotes(arg.getNotes());
            entity.setStartDate(arg.getStartDate());
            entity.setEndDate(arg.getEndDate());
            entity.setTargetAmount(arg.getTargetAmount());
            entity.setStatus(arg.getStatus());
            entity.setCreatedByAccountId(arg.getCreatedByAccountId());
            return entity;
        });
        when(donationCampaignRepository.findById(5L)).thenReturn(Optional.of(entity));

        // 1. Tạo mới ở trạng thái DRAFT
        DonationCampaignResponse created = donationService.createCampaign(createReq, 2L);
        assertEquals(5L, created.getId());
        assertEquals("DRAFT", created.getStatus());

        // Chưa kích hoạt thì F06 chưa thể thu tiền đóng góp
        AppException notActiveYet = assertThrows(AppException.class,
                () -> donationService.getActiveDonationCampaign(5L));
        assertEquals("DONATION_CAMPAIGN_NOT_ACTIVE", notActiveYet.getErrorCode());

        // Không được đóng chiến dịch đang ở trạng thái DRAFT
        assertEquals("INVALID_CAMPAIGN_STATE",
                assertThrows(AppException.class, () -> donationService.closeCampaign(5L)).getErrorCode());

        // 2. Kích hoạt (DRAFT -> ACTIVE)
        DonationCampaignResponse activated = donationService.activateCampaign(5L);
        assertEquals("ACTIVE", activated.getStatus());
        assertEquals("ACTIVE", donationService.getActiveDonationCampaign(5L).getStatus());

        // 3. Cập nhật mục tiêu/mô tả khi đang ACTIVE
        UpdateDonationCampaignRequest updateReq = new UpdateDonationCampaignRequest();
        updateReq.setTargetAmount(new BigDecimal("25000000"));
        DonationCampaignResponse updated = donationService.updateCampaign(5L, updateReq);
        assertEquals(new BigDecimal("25000000"), updated.getTargetAmount());

        // 4. Đóng chiến dịch (ACTIVE -> CLOSED)
        DonationCampaignResponse closed = donationService.closeCampaign(5L);
        assertEquals("CLOSED", closed.getStatus());

        // Đã CLOSED thì không được hủy hoặc sửa nữa
        assertEquals("INVALID_CAMPAIGN_STATE",
                assertThrows(AppException.class, () -> donationService.cancelCampaign(5L)).getErrorCode());
        assertEquals("INVALID_CAMPAIGN_STATE",
                assertThrows(AppException.class, () -> donationService.updateCampaign(5L, updateReq)).getErrorCode());

        // Tuyệt đối không sinh công nợ (FeeObligation)
        verifyNoInteractions(feeObligationRepository);
    }

    @Test
    void residentOnlySeesActiveAndClosedDonationCampaigns() {
        UserPrincipal resident = new UserPrincipal(3L, 3L, "cudan", "", "RESIDENT");

        DonationCampaign draft = new DonationCampaign();
        draft.setId(1L);
        draft.setTitle("Bản nháp");
        draft.setStatus(DonationCampaign.DonationStatus.DRAFT);

        DonationCampaign active = new DonationCampaign();
        active.setId(2L);
        active.setTitle("Đang mở");
        active.setStatus(DonationCampaign.DonationStatus.ACTIVE);

        when(donationCampaignRepository.findById(1L)).thenReturn(Optional.of(draft));
        when(donationCampaignRepository.findByStatusInOrderByCreatedAtDescIdDesc(any()))
                .thenReturn(List.of(active));

        assertEquals("FORBIDDEN",
                assertThrows(AppException.class, () -> donationService.getCampaignById(resident, 1L)).getErrorCode());

        PageResponse<DonationCampaignResponse> page = donationService.getCampaignsPage(resident, null, 0, 20);
        assertEquals(1, page.items().size());
        assertEquals("Đang mở", page.items().getFirst().getCampaignName());
    }

    @Test
    void financialSummaryCalculatorExcludesCancelledAndReversedAndNeverTreatsDonationsAsDebt() {
        CollectionCampaign activeCamp = new CollectionCampaign();
        activeCamp.setId(10L);
        activeCamp.setDueDate(LocalDate.of(2026, 11, 15));
        activeCamp.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);

        CollectionCampaign cancelledCamp = new CollectionCampaign();
        cancelledCamp.setId(11L);
        cancelledCamp.setDueDate(LocalDate.of(2026, 11, 15));
        cancelledCamp.setStatus(CollectionCampaign.CampaignStatus.CANCELLED);

        FeeObligation paidOb = obligation(100L, 10L, 101L, "493500", FeeObligation.PaymentStatus.PAID);
        FeeObligation overdueOb = obligation(101L, 10L, 102L, "350000", FeeObligation.PaymentStatus.UNPAID);
        FeeObligation cancelledOb = obligation(102L, 11L, 101L, "999999", FeeObligation.PaymentStatus.CANCELLED);

        Payment confirmedFeePayment = payment(1L, 100L, null, 101L, "493500", Payment.PaymentStatus.CONFIRMED);
        Payment reversedFeePayment = payment(2L, 101L, null, 102L, "350000", Payment.PaymentStatus.REVERSED);

        MandatoryFeeSummaryDto mandatorySummary = FinancialSummaryCalculator.summarizeMandatoryFees(
                List.of(activeCamp, cancelledCamp),
                List.of(paidOb, overdueOb, cancelledOb),
                List.of(confirmedFeePayment, reversedFeePayment),
                LocalDate.of(2026, 11, 20) // Sau hạn nộp 15/11 -> overdueOb được tính là OVERDUE
        );

        assertEquals(new BigDecimal("843500"), mandatorySummary.totalDue());
        assertEquals(new BigDecimal("493500"), mandatorySummary.totalCollected());
        assertEquals(new BigDecimal("350000"), mandatorySummary.outstanding());
        assertEquals(1L, mandatorySummary.paidCount());
        assertEquals(0L, mandatorySummary.unpaidCount());
        assertEquals(1L, mandatorySummary.overdueCount());
        assertEquals(1L, mandatorySummary.cancelledCount());

        // Thống kê đóng góp tự nguyện riêng biệt (2 lần đóng từ căn 101 + 1 lần đảo từ căn 102 + 1 lần hợp lệ từ căn 103)
        DonationCampaign donationCamp = new DonationCampaign();
        donationCamp.setId(5L);
        donationCamp.setTitle("Quỹ khuyến học");
        donationCamp.setTargetAmount(new BigDecimal("5000000"));

        Payment d1 = payment(10L, null, 5L, 101L, "200000", Payment.PaymentStatus.CONFIRMED);
        Payment d2 = payment(11L, null, 5L, 101L, "100000", Payment.PaymentStatus.CONFIRMED);
        Payment d3Reversed = payment(12L, null, 5L, 102L, "500000", Payment.PaymentStatus.REVERSED);
        Payment d4 = payment(13L, null, 5L, 103L, "300000", Payment.PaymentStatus.CONFIRMED);

        DonationCampaignSummaryDto donationSummary = FinancialSummaryCalculator.summarizeDonationCampaign(
                donationCamp,
                List.of(d1, d2, d3Reversed, d4)
        );

        // 200k + 100k + 300k = 600k (loại 500k đã REVERSED); số căn hộ tham gia khác nhau = 2 (101 và 103)
        assertEquals(new BigDecimal("600000"), donationSummary.donationTotalReceived());
        assertEquals(2L, donationSummary.donationParticipantCount());
    }

    private static FeeObligation obligation(Long id, Long campId, Long aptId, String amount, FeeObligation.PaymentStatus status) {
        FeeObligation ob = new FeeObligation();
        ob.setId(id);
        ob.setCampaignId(campId);
        ob.setApartmentId(aptId);
        ob.setAmountDue(new BigDecimal(amount));
        ob.setPaymentStatus(status);
        return ob;
    }

    private static Payment payment(Long id, Long obId, Long donId, Long aptId, String amount, Payment.PaymentStatus status) {
        Payment p = new Payment();
        p.setId(id);
        p.setObligationId(obId);
        p.setDonationCampaignId(donId);
        p.setApartmentId(aptId);
        p.setAmount(new BigDecimal(amount));
        p.setPaymentStatus(status);
        return p;
    }
}
