package com.bluemoon.service.impl;

import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.report.*;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeType;
import com.bluemoon.entity.Household;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.repository.HouseholdRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.ApartmentService;
import com.bluemoon.service.PaymentService;
import com.bluemoon.service.ResidentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock CollectionCampaignRepository collectionCampaignRepository;
    @Mock FeeObligationRepository feeObligationRepository;
    @Mock FeeTypeRepository feeTypeRepository;
    @Mock DonationCampaignRepository donationCampaignRepository;
    @Mock PaymentService paymentService;
    @Mock ApartmentQueryService apartmentQueryService;
    @Mock ApartmentService apartmentService;
    @Mock ResidentService residentService;
    @Mock HouseholdRepository householdRepository;

    @InjectMocks ReportServiceImpl reportService;

    private final UserPrincipal bqt = new UserPrincipal(1L, 1L, "bqt", "", "BQT");
    private final UserPrincipal resident = new UserPrincipal(3L, 3L, "resident.lehoa", "", "RESIDENT");

    @Test
    void dashboardAndMandatorySummaryExcludeCancelledCampaignsAndReversedPaymentsAndComputeDynamicOverdue() {
        when(apartmentService.getApartments(isNull(), isNull(), isNull(), eq(0), anyInt()))
                .thenReturn(new PageResponse<>(List.of(
                        new ApartmentDto("101", "A-101", new BigDecimal("60.00"), true),
                        new ApartmentDto("102", "A-102", new BigDecimal("80.00"), true),
                        new ApartmentDto("103", "A-103", new BigDecimal("50.00"), false)
                ), 0, 100, 3, 1));
        when(residentService.getResidents(isNull(), eq(0), eq(1)))
                .thenReturn(new PageResponse<>(List.of(), 0, 1, 12, 12));

        FeeType mgmt = feeType(1L, "Phí quản lý");
        when(feeTypeRepository.findAll()).thenReturn(List.of(mgmt));

        CollectionCampaign octCamp = campaign(10L, 1L, "Phí quản lý T10/2026", "2026-10",
                LocalDate.now().minusDays(5), CollectionCampaign.CampaignStatus.ACTIVE);
        CollectionCampaign novCamp = campaign(11L, 1L, "Phí quản lý T11/2026", "2026-11",
                LocalDate.now().plusDays(10), CollectionCampaign.CampaignStatus.ACTIVE);
        CollectionCampaign cancelledCamp = campaign(12L, 1L, "Phí quản lý T09 hủy", "2026-09",
                LocalDate.now().minusDays(30), CollectionCampaign.CampaignStatus.CANCELLED);
        when(collectionCampaignRepository.findAll()).thenReturn(List.of(octCamp, novCamp, cancelledCamp));

        // Nghĩa vụ 1: PAID (420.000)
        FeeObligation obPaid = obligation(1001L, 10L, 101L, "420000", FeeObligation.PaymentStatus.PAID);
        // Nghĩa vụ 2: Lưu DB là UNPAID nhưng dueDate quá hạn -> động thành OVERDUE (560.000)
        FeeObligation obOverdueDynamic = obligation(1002L, 10L, 102L, "560000", FeeObligation.PaymentStatus.UNPAID);
        // Nghĩa vụ 3: UNPAID chưa quá hạn (420.000)
        FeeObligation obUnpaid = obligation(1003L, 11L, 101L, "420000", FeeObligation.PaymentStatus.UNPAID);
        // Nghĩa vụ 4: thuộc đợt thu đã CANCELLED (999.000) -> loại khỏi totalDue
        FeeObligation obInCancelledCamp = obligation(1004L, 12L, 101L, "999000", FeeObligation.PaymentStatus.UNPAID);
        when(feeObligationRepository.findAll()).thenReturn(List.of(obPaid, obOverdueDynamic, obUnpaid, obInCancelledCamp));

        DonationCampaign activeDonation = donation(20L, "Quỹ khuyến học", "5000000", DonationCampaign.DonationStatus.ACTIVE);
        when(donationCampaignRepository.findAll()).thenReturn(List.of(activeDonation));

        // Thanh toán hợp lệ cho obPaid: 420.000
        PaymentResponse p1 = payment(501L, 1001L, null, 101L, "420000", "CASH", "CONFIRMED",
                LocalDateTime.of(2026, 10, 15, 9, 0));
        // Thanh toán đã đảo cho obOverdueDynamic: 560.000 -> KHÔNG được cộng vào totalCollected
        PaymentResponse pReversed = payment(502L, 1002L, null, 102L, "560000", "QR", "REVERSED",
                LocalDateTime.of(2026, 10, 16, 10, 0));
        // Đóng góp tự nguyện hợp lệ (cùng căn 101 đóng 2 lần -> participantCount = 1)
        PaymentResponse d1 = payment(503L, null, 20L, 101L, "200000", "CASH", "CONFIRMED",
                LocalDateTime.of(2026, 10, 18, 11, 0));
        PaymentResponse d2 = payment(504L, null, 20L, 101L, "300000", "QR", "CONFIRMED",
                LocalDateTime.of(2026, 10, 19, 11, 0));
        // Đóng góp đã đảo của căn 102 -> loại bỏ
        PaymentResponse dReversed = payment(505L, null, 20L, 102L, "1000000", "CASH", "REVERSED",
                LocalDateTime.of(2026, 10, 20, 11, 0));

        when(paymentService.getAllPayments(isNull(), any(), isNull(), any()))
                .thenReturn(List.of(p1, pReversed, d1, d2, dReversed));

        DashboardReportResponse dashboard = reportService.getDashboardReport(bqt, null);
        assertEquals(3, dashboard.totalApartments());
        assertEquals(2, dashboard.activeApartments());
        assertEquals(1, dashboard.inactiveApartments());
        assertEquals(12, dashboard.totalResidents());
        assertEquals(2, dashboard.openCampaignCount());
        assertEquals(1, dashboard.activeDonationCampaignCount());
        // totalDue = 420000 + 560000 + 420000 = 1400000
        assertEquals(new BigDecimal("1400000"), dashboard.mandatorySummary().totalDue());
        assertEquals(new BigDecimal("420000"), dashboard.mandatorySummary().totalCollected());
        assertEquals(new BigDecimal("980000"), dashboard.mandatorySummary().outstanding());
        assertEquals(new BigDecimal("30.00"), dashboard.mandatorySummary().collectionRate());
        assertEquals(1, dashboard.mandatorySummary().paidCount());
        assertEquals(1, dashboard.mandatorySummary().unpaidCount());
        assertEquals(1, dashboard.mandatorySummary().overdueCount());
        assertEquals(1, dashboard.mandatorySummary().cancelledCount());
        // Donation: 200k + 300k = 500k, 1 căn hộ duy nhất (101)
        assertEquals(new BigDecimal("500000"), dashboard.donationTotalReceived());
        assertEquals(1, dashboard.donationParticipantCount());
        assertEquals(2, dashboard.byPeriod().size());

        // Kiểm tra summary theo kỳ 2026-10 và nhóm theo căn hộ
        MandatoryFeeSummaryReportResponse octSummary = reportService.getMandatoryFeeSummary(
                bqt, "2026-10", 1L, null, null, null
        );
        assertEquals(new BigDecimal("980000"), octSummary.totalDue());
        assertEquals(new BigDecimal("420000"), octSummary.totalCollected());
        assertEquals(new BigDecimal("560000"), octSummary.outstanding());
        assertEquals(2, octSummary.byApartment().size());
        ApartmentFeeBreakdownDto apt102 = octSummary.byApartment().stream()
                .filter(a -> "A-102".equals(a.apartmentNumber()))
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("560000"), apt102.outstanding());
        assertEquals(1, apt102.overdueCount());
    }

    @Test
    void obligationsAndPaymentsReportSupportFiltersAndKeepReversedInHistory() {
        when(apartmentService.getApartments(isNull(), isNull(), isNull(), eq(0), anyInt()))
                .thenReturn(new PageResponse<>(List.of(
                        new ApartmentDto("101", "A-101", new BigDecimal("60.00"), true),
                        new ApartmentDto("102", "A-102", new BigDecimal("80.00"), true)
                ), 0, 100, 2, 1));
        when(feeTypeRepository.findAll()).thenReturn(List.of(feeType(1L, "Phí quản lý")));

        CollectionCampaign octCamp = campaign(10L, 1L, "Phí quản lý T10/2026", "2026-10",
                LocalDate.now().minusDays(2), CollectionCampaign.CampaignStatus.ACTIVE);
        when(collectionCampaignRepository.findAllById(any())).thenReturn(List.of(octCamp));

        FeeObligation ob1 = obligation(1001L, 10L, 101L, "420000", FeeObligation.PaymentStatus.PAID);
        FeeObligation ob2 = obligation(1002L, 10L, 102L, "560000", FeeObligation.PaymentStatus.UNPAID);
        when(feeObligationRepository.findAll()).thenReturn(List.of(ob1, ob2));
        when(feeObligationRepository.findAllById(any())).thenReturn(List.of(ob1, ob2));

        PaymentResponse pConfirmed = payment(501L, 1001L, null, 101L, "420000", "CASH", "CONFIRMED",
                LocalDateTime.of(2026, 10, 15, 9, 0));
        PaymentResponse pReversed = payment(502L, 1002L, null, 102L, "560000", "QR", "REVERSED",
                LocalDateTime.of(2026, 10, 20, 14, 0));
        when(paymentService.getAllPayments(isNull(), any(), isNull(), any()))
                .thenReturn(List.of(pConfirmed, pReversed));

        // Lọc nghĩa vụ OVERDUE (suy diễn động từ UNPAID + quá hạn)
        PageResponse<FeeObligationReportItemDto> overduePage = reportService.getMandatoryFeeObligations(
                bqt, "2026-10", 1L, null, null, "OVERDUE", "A-102", 0, 10
        );
        assertEquals(1, overduePage.totalElements());
        assertEquals("OVERDUE", overduePage.items().getFirst().paymentStatus());
        assertEquals(new BigDecimal("560000"), overduePage.items().getFirst().outstandingAmount());

        // Lịch sử giao dịch vẫn hiển thị bản ghi REVERSED khi tra cứu
        PageResponse<PaymentReportItemDto> reversedHistory = reportService.getPaymentsReport(
                bqt, null, 10L, 1L, "2026-10", null, "MANDATORY", "QR", "REVERSED",
                "2026-10-18", "2026-10-25", 0, 10
        );
        assertEquals(1, reversedHistory.totalElements());
        assertEquals("REVERSED", reversedHistory.items().getFirst().paymentStatus());
        assertEquals(502L, reversedHistory.items().getFirst().id());
    }

    @Test
    void donationReportsCalculateProgressExcludeReversedAndThrow404ForMissingCampaign() {
        DonationCampaign dCamp = donation(20L, "Quỹ Tết thiếu nhi", "1000000", DonationCampaign.DonationStatus.ACTIVE);
        when(donationCampaignRepository.findAll()).thenReturn(List.of(dCamp));
        when(donationCampaignRepository.findById(20L)).thenReturn(Optional.of(dCamp));
        when(donationCampaignRepository.findById(999L)).thenReturn(Optional.empty());

        PaymentResponse dConfirmed = payment(601L, null, 20L, 101L, "250000", "BANK_TRANSFER", "CONFIRMED",
                LocalDateTime.of(2026, 12, 5, 8, 30));
        PaymentResponse dReversed = payment(602L, null, 20L, 102L, "500000", "CASH", "REVERSED",
                LocalDateTime.of(2026, 12, 6, 9, 0));
        when(paymentService.getAllPayments(isNull(), any(), isNull(), any()))
                .thenReturn(List.of(dConfirmed, dReversed));
        when(apartmentService.getApartments(isNull(), isNull(), isNull(), eq(0), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 100, 0, 0));

        DonationSummaryReportResponse summary = reportService.getDonationSummary(bqt, "ACTIVE", null);
        assertEquals(1, summary.campaignCount());
        assertEquals(new BigDecimal("250000"), summary.donationTotalReceived());
        assertEquals(1, summary.donationParticipantCount());
        assertEquals(new BigDecimal("25.00"), summary.campaigns().getFirst().progressPercent());

        // Chi tiết giao dịch đợt đóng góp vẫn xem được cả REVERSED
        PageResponse<PaymentReportItemDto> details = reportService.getDonationCampaignPayments(
                bqt, 20L, null, null, null, null, null, 0, 20
        );
        assertEquals(2, details.totalElements());

        AppException notFound = assertThrows(AppException.class, () ->
                reportService.getDonationCampaignPayments(bqt, 999L, null, null, null, null, null, 0, 20));
        assertEquals("DONATION_CAMPAIGN_NOT_FOUND", notFound.getErrorCode());
    }

    @Test
    void residentSelfServiceScopesStrictlyToCurrentApartmentAndBlocksOtherApartment() {
        when(apartmentQueryService.getCurrentApartmentForAccount(3L))
                .thenReturn(new ResidentApartmentScope(3L, 30L, 101L));
        when(apartmentService.getApartments(isNull(), isNull(), isNull(), eq(0), anyInt()))
                .thenReturn(new PageResponse<>(List.of(
                        new ApartmentDto("101", "A-101", new BigDecimal("60.00"), true)
                ), 0, 100, 1, 1));
        when(feeTypeRepository.findAll()).thenReturn(List.of(feeType(1L, "Phí dịch vụ")));

        CollectionCampaign camp = campaign(10L, 1L, "Phí dịch vụ T11", "2026-11",
                LocalDate.now().plusDays(7), CollectionCampaign.CampaignStatus.ACTIVE);
        when(collectionCampaignRepository.findAllById(any())).thenReturn(List.of(camp));

        FeeObligation ob = obligation(1001L, 10L, 101L, "150000", FeeObligation.PaymentStatus.UNPAID);
        when(feeObligationRepository.findByApartmentId(101L)).thenReturn(List.of(ob));

        PaymentResponse donationPay = payment(701L, null, 20L, 101L, "100000", "QR", "CONFIRMED",
                LocalDateTime.of(2026, 11, 10, 10, 0));
        when(paymentService.getAllPayments(eq(resident), eq(101L), isNull(), any()))
                .thenReturn(List.of(donationPay));

        MyFinancialSummaryResponse mySummary = reportService.getMyFinancialSummary(resident, null);
        assertEquals(101L, mySummary.apartmentId());
        assertEquals("A-101", mySummary.apartmentNumber());
        assertEquals(new BigDecimal("150000"), mySummary.totalDue());
        assertEquals(BigDecimal.ZERO, mySummary.totalCollected());
        assertEquals(new BigDecimal("150000"), mySummary.outstanding());
        assertEquals(new BigDecimal("100000"), mySummary.donationTotalContributed());
        assertEquals(1, mySummary.donationCampaignParticipatedCount());

        PageResponse<PaymentReportItemDto> myDonations = reportService.getMyDonations(
                resident, null, null, null, null, null, 0, 20
        );
        assertEquals(1, myDonations.totalElements());
        assertEquals("DONATION", myDonations.items().getFirst().paymentType());

        // Cố tình truyền apartmentId của căn hộ khác (102) -> bị chặn 403 RESIDENT_APARTMENT_SCOPE_FORBIDDEN
        AppException forbidden = assertThrows(AppException.class, () ->
                reportService.getMyFeeObligations(resident, 102L, null, null, null, 0, 20));
        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN", forbidden.getErrorCode());
    }

    @Test
    void residentWithoutCurrentApartmentReceivesZeroSummaryAndEmptyPages() {
        when(apartmentQueryService.getCurrentApartmentForAccount(3L))
                .thenReturn(new ResidentApartmentScope(3L, 30L, null));

        MyFinancialSummaryResponse summary = reportService.getMyFinancialSummary(resident, null);
        assertNull(summary.apartmentId());
        assertEquals(BigDecimal.ZERO, summary.totalDue());
        assertEquals(0, reportService.getMyFeeObligations(resident, null, null, null, null, 0, 20).totalElements());
        assertEquals(0, reportService.getMyPayments(resident, null, null, null, null, null, null, 0, 20).totalElements());
    }

    @Test
    void invalidFiltersThrow400BadRequestInsteadOf500() {
        assertEquals("INVALID_FEE_PERIOD",
                assertThrows(AppException.class, () -> reportService.getDashboardReport(bqt, "11/2026")).getErrorCode());
        assertEquals("INVALID_CAMPAIGN_STATUS",
                assertThrows(AppException.class, () -> reportService.getMandatoryFeeSummary(bqt, null, null, null, null, "BAD")).getErrorCode());
        assertEquals("INVALID_PAYMENT_STATUS",
                assertThrows(AppException.class, () -> reportService.getMandatoryFeeObligations(bqt, null, null, null, null, "WRONG", null, 0, 10)).getErrorCode());
        assertEquals("INVALID_DATE_RANGE",
                assertThrows(AppException.class, () -> reportService.getPaymentsReport(bqt, null, null, null, null, null, null, null, null, "2026-12-10", "2026-12-01", 0, 10)).getErrorCode());
        assertEquals("INVALID_PAYMENT_METHOD",
                assertThrows(AppException.class, () -> reportService.getPaymentsReport(bqt, null, null, null, null, null, null, "CRYPTO", null, null, null, 0, 10)).getErrorCode());
    }

    @Test
    void feeReportExportUsesSameFiltersAsSummaryAndTotalsMatchRows() {
        when(apartmentService.getApartments(isNull(), isNull(), isNull(), eq(0), anyInt()))
                .thenReturn(new PageResponse<>(List.of(
                        new ApartmentDto("101", "A-101", new BigDecimal("60.00"), true),
                        new ApartmentDto("102", "A-102", new BigDecimal("80.00"), true)
                ), 0, 100, 2, 1));
        when(feeTypeRepository.findAll()).thenReturn(List.of(feeType(1L, "Phí quản lý")));
        List<CollectionCampaign> campaigns = List.of(
                campaign(10L, 1L, "Phí quản lý T10/2026", "2026-10", LocalDate.now().minusDays(5), CollectionCampaign.CampaignStatus.ACTIVE),
                campaign(11L, 1L, "Phí quản lý T11/2026", "2026-11", LocalDate.now().plusDays(10), CollectionCampaign.CampaignStatus.ACTIVE),
                campaign(12L, 1L, "Phí quản lý T09 hủy", "2026-09", LocalDate.now().minusDays(30), CollectionCampaign.CampaignStatus.CANCELLED));
        when(collectionCampaignRepository.findAll()).thenReturn(campaigns);
        when(collectionCampaignRepository.findAllById(any())).thenReturn(campaigns);
        FeeObligation paid = obligation(1001L, 10L, 101L, "420000", FeeObligation.PaymentStatus.PAID);
        FeeObligation overdue = obligation(1002L, 10L, 102L, "560000", FeeObligation.PaymentStatus.UNPAID);
        FeeObligation unpaid = obligation(1003L, 11L, 101L, "420000", FeeObligation.PaymentStatus.UNPAID);
        FeeObligation inCancelled = obligation(1004L, 12L, 101L, "999000", FeeObligation.PaymentStatus.UNPAID);
        paid.setHouseholdId(7L);
        overdue.setHouseholdId(8L);
        unpaid.setHouseholdId(7L);
        inCancelled.setHouseholdId(7L);
        when(feeObligationRepository.findAll()).thenReturn(List.of(paid, overdue, unpaid, inCancelled));
        Household an = new Household("Hộ Nguyễn Văn An", null);
        an.setHouseholdId(7L);
        Household binh = new Household("Hộ Trần Thị Bình", null);
        binh.setHouseholdId(8L);
        when(householdRepository.findAll()).thenReturn(List.of(an, binh));
        when(paymentService.getAllPayments(isNull(), isNull(), isNull(), isNull())).thenReturn(List.of(
                payment(501L, 1001L, null, 101L, "420000", "CASH", "CONFIRMED", LocalDateTime.of(2026, 10, 15, 9, 0)),
                payment(502L, 1002L, null, 102L, "560000", "QR", "REVERSED", LocalDateTime.of(2026, 10, 16, 10, 0))));

        FeeReportExportData data = reportService.getFeeReportExportData(bqt, null, 1L, "ACTIVE");
        MandatoryFeeSummaryReportResponse summary = reportService.getMandatoryFeeSummary(bqt, null, 1L, null, null, "ACTIVE");

        assertEquals(3, data.rows().size());
        assertEquals(new BigDecimal("1400000"), data.totalDue());
        assertEquals(new BigDecimal("420000"), data.totalCollected());
        assertEquals(new BigDecimal("980000"), data.outstanding());
        assertEquals(summary.totalDue(), data.totalDue());
        assertEquals(summary.totalCollected(), data.totalCollected());
        assertEquals(summary.outstanding(), data.outstanding());
        assertEquals(data.totalDue(), data.rows().stream().map(FeeReportExportData.Row::amountDue).reduce(BigDecimal.ZERO, BigDecimal::add));

        FeeReportExportData.Row overdueRow = data.rows().stream()
                .filter(r -> "A-102".equals(r.apartmentNumber())).findFirst().orElseThrow();
        assertEquals("OVERDUE", overdueRow.status());
        assertEquals("Hộ Trần Thị Bình", overdueRow.householdName());
        assertNull(overdueRow.paidAt());
        FeeReportExportData.Row paidRow = data.rows().stream()
                .filter(r -> "PAID".equals(r.status())).findFirst().orElseThrow();
        assertEquals(LocalDateTime.of(2026, 10, 15, 9, 0), paidRow.paidAt());
        assertEquals("Hộ Nguyễn Văn An", paidRow.householdName());
    }

    private FeeType feeType(Long id, String name) {
        FeeType ft = new FeeType();
        ft.setId(id);
        ft.setName(name);
        ft.setDefaultUnitPrice(new BigDecimal("7000.00"));
        ft.setUnit("VND/m2/month");
        ft.setIsActive(true);
        return ft;
    }

    private CollectionCampaign campaign(Long id, Long feeTypeId, String title, String period,
                                        LocalDate dueDate, CollectionCampaign.CampaignStatus status) {
        CollectionCampaign c = new CollectionCampaign();
        c.setId(id);
        c.setFeeTypeId(feeTypeId);
        c.setTitle(title);
        c.setCyclePeriod(period);
        c.setStartDate(dueDate.minusDays(15));
        c.setDueDate(dueDate);
        c.setStatus(status);
        c.setAppliedUnitPrice(new BigDecimal("7000.00"));
        return c;
    }

    private FeeObligation obligation(Long id, Long campaignId, Long apartmentId, String amount,
                                     FeeObligation.PaymentStatus status) {
        FeeObligation o = new FeeObligation();
        o.setId(id);
        o.setCampaignId(campaignId);
        o.setApartmentId(apartmentId);
        o.setAreaSnapshot(new BigDecimal("60.00"));
        o.setUnitPriceSnapshot(new BigDecimal("7000.00"));
        o.setAmountDue(new BigDecimal(amount));
        o.setPaymentStatus(status);
        return o;
    }

    private DonationCampaign donation(Long id, String title, String target, DonationCampaign.DonationStatus status) {
        DonationCampaign d = new DonationCampaign();
        d.setId(id);
        d.setTitle(title);
        d.setTargetAmount(target != null ? new BigDecimal(target) : null);
        d.setStartDate(LocalDate.of(2026, 10, 1));
        d.setEndDate(LocalDate.of(2026, 12, 31));
        d.setStatus(status);
        return d;
    }

    private PaymentResponse payment(Long id, Long obligationId, Long donationId, Long apartmentId,
                                    String amount, String method, String status, LocalDateTime paidAt) {
        PaymentResponse p = new PaymentResponse();
        p.setId(id);
        p.setObligationId(obligationId);
        p.setDonationCampaignId(donationId);
        p.setApartmentId(apartmentId);
        p.setAmount(new BigDecimal(amount));
        p.setPaymentMethod(method);
        p.setPaymentStatus(status);
        p.setPaymentSource("MANUAL");
        p.setPaidAt(paidAt);
        return p;
    }
}
