package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.FeeTypeDto;
import com.bluemoon.dto.fee.PayableObligationSnapshot;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeObligationHistory;
import com.bluemoon.entity.FeeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.repository.PaymentRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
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
class F05CoreServiceTest {

    @Mock FeeTypeRepository feeTypeRepository;
    @Mock CollectionCampaignRepository collectionCampaignRepository;
    @Mock FeeObligationRepository feeObligationRepository;
    @Mock DonationCampaignRepository donationCampaignRepository;
    @Mock ApartmentQueryService apartmentQueryService;
    @Mock PaymentRepository paymentRepository;

    @InjectMocks FeeTypeServiceImpl feeTypeService;
    @InjectMocks FeeObligationServiceImpl feeObligationService;
    @InjectMocks DonationCampaignServiceImpl donationCampaignService;

    @Test
    void updateDefaultUnitPriceUpdatesFeeTypeOnly() {
        FeeType feeType = new FeeType();
        feeType.setId(1L);
        feeType.setName("Phí quản lý");
        feeType.setDefaultUnitPrice(new BigDecimal("7000.00"));
        feeType.setUnit("VND/m2/month");
        feeType.setIsActive(true);

        when(feeTypeRepository.findById(1L)).thenReturn(Optional.of(feeType));
        when(feeTypeRepository.save(any(FeeType.class))).thenAnswer(inv -> inv.getArgument(0));

        FeeTypeDto updated = feeTypeService.updateDefaultUnitPrice(1L, new BigDecimal("7500"));

        assertEquals(new BigDecimal("7500.00"), updated.getDefaultUnitPrice());
        verifyNoInteractions(feeObligationRepository, collectionCampaignRepository);
    }

    @Test
    void getPayableObligationRejectsPaidAndCancelled() {
        FeeObligation paid = new FeeObligation();
        paid.setId(10L);
        paid.setPaymentStatus(FeeObligation.PaymentStatus.PAID);
        when(feeObligationRepository.findById(10L)).thenReturn(Optional.of(paid));

        AppException ex1 = assertThrows(AppException.class, () -> feeObligationService.getPayableObligation(10L));
        assertEquals("OBLIGATION_ALREADY_PAID", ex1.getErrorCode());

        FeeObligation cancelled = new FeeObligation();
        cancelled.setId(11L);
        cancelled.setPaymentStatus(FeeObligation.PaymentStatus.CANCELLED);
        when(feeObligationRepository.findById(11L)).thenReturn(Optional.of(cancelled));

        AppException ex2 = assertThrows(AppException.class, () -> feeObligationService.getPayableObligation(11L));
        assertEquals("OBLIGATION_CANCELLED", ex2.getErrorCode());
    }

    @Test
    void getPayableObligationReturnsSnapshotForUnpaidObligation() {
        FeeObligation unpaid = new FeeObligation();
        unpaid.setId(12L);
        unpaid.setCampaignId(2L);
        unpaid.setApartmentId(101L);
        unpaid.setAmountDue(new BigDecimal("493500"));
        unpaid.setPaymentStatus(FeeObligation.PaymentStatus.UNPAID);

        CollectionCampaign campaign = new CollectionCampaign();
        campaign.setId(2L);
        campaign.setDueDate(LocalDate.now().plusDays(5));
        campaign.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);

        when(feeObligationRepository.findById(12L)).thenReturn(Optional.of(unpaid));
        when(collectionCampaignRepository.findById(2L)).thenReturn(Optional.of(campaign));

        PayableObligationSnapshot snapshot = feeObligationService.getPayableObligation(12L);
        assertEquals(12L, snapshot.getObligationId());
        assertEquals(101L, snapshot.getApartmentId());
        assertEquals(new BigDecimal("493500"), snapshot.getAmountDue());
        assertEquals("UNPAID", snapshot.getPaymentStatus());
    }

    @Test
    void recalculateAfterReversalUsesCampaignDueDate() {
        FeeObligation paid = new FeeObligation();
        paid.setId(15L);
        paid.setCampaignId(3L);
        paid.setPaymentStatus(FeeObligation.PaymentStatus.PAID);

        CollectionCampaign pastDueCampaign = new CollectionCampaign();
        pastDueCampaign.setId(3L);
        pastDueCampaign.setDueDate(LocalDate.now().minusDays(1));
        pastDueCampaign.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);

        when(feeObligationRepository.findById(15L)).thenReturn(Optional.of(paid));
        when(collectionCampaignRepository.findById(3L)).thenReturn(Optional.of(pastDueCampaign));

        FeeObligation.PaymentStatus status = feeObligationService.recalculateAfterReversal(15L);
        assertEquals(FeeObligation.PaymentStatus.OVERDUE, status);
        // Trạng thái lưu xuống DB bắt buộc là UNPAID (không lưu cứng OVERDUE xuống DB)
        assertEquals(FeeObligation.PaymentStatus.UNPAID, paid.getPaymentStatus());
    }

    @Test
    void residentCannotQueryAnotherApartmentObligations() {
        UserPrincipal resident = new UserPrincipal(3L, 3L, "cudan", "", "RESIDENT");
        when(apartmentQueryService.getCurrentApartmentForAccount(3L))
                .thenReturn(new ResidentApartmentScope(3L, 3L, 101L));

        AppException ex = assertThrows(AppException.class,
                () -> feeObligationService.getObligationsForViewer(resident, null, 102L));
        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void createDonationCampaignStartsAsDraftAndNeverCreatesObligation() {
        CreateDonationCampaignRequest req = new CreateDonationCampaignRequest();
        req.setCampaignName("Quỹ vì người nghèo");
        req.setStartDate(LocalDate.of(2026, 11, 1));
        req.setEndDate(LocalDate.of(2026, 11, 30));
        req.setTargetAmount(new BigDecimal("10000000"));

        when(donationCampaignRepository.save(any(DonationCampaign.class))).thenAnswer(inv -> {
            DonationCampaign c = inv.getArgument(0);
            c.setId(1L);
            return c;
        });

        var res = donationCampaignService.createCampaign(req, 1L);
        assertEquals("DRAFT", res.getStatus());
        assertEquals(new BigDecimal("10000000"), res.getTargetAmount());
        verifyNoInteractions(feeObligationRepository);

        // Verify FeeObligationHistory defaults as well
        FeeObligationHistory history = new FeeObligationHistory();
        history.setObligationId(1L);
        assertEquals(FeeObligationHistory.ResolutionStatus.NOT_REQUIRED, history.getResolutionStatus());
    }
}
