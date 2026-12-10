package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CampaignTargetDto;
import com.bluemoon.dto.fee.FeeCampaignPreviewRequest;
import com.bluemoon.dto.fee.FeeCampaignPreviewResponse;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.entity.FeeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeObligationQueryService;
import com.bluemoon.service.FeeTypeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeeCampaignPreviewServiceTest {

    @Mock FeeTypeRepository feeTypeRepository;
    @Mock FeeTypeService feeTypeService;
    @Mock CollectionCampaignRepository collectionCampaignRepository;
    @Mock FeeObligationRepository feeObligationRepository;
    @Mock FeeObligationQueryService feeObligationQueryService;
    @Mock ApartmentQueryService apartmentQueryService;

    @InjectMocks FeeCampaignServiceImpl service;

    @org.junit.jupiter.api.BeforeEach
    void everyApartmentHasAHouseholdInThePeriod() {
        lenient().when(apartmentQueryService.findHouseholdIdForPeriod(any(), any())).thenReturn(Optional.of(1L));
    }

    private static FeeType activeFeeType(Long id, String name, String price) {
        FeeType ft = new FeeType();
        ft.setId(id);
        ft.setName(name);
        ft.setDefaultUnitPrice(new BigDecimal(price));
        ft.setUnit("VND/m2/tháng");
        ft.setIsActive(true);
        return ft;
    }

    private static FeeCampaignPreviewRequest baseRequest(Long feeTypeId, CampaignTargetDto target) {
        FeeCampaignPreviewRequest req = new FeeCampaignPreviewRequest();
        req.setFeeTypeId(feeTypeId);
        req.setCampaignName("Phí quản lý tháng 11/2026");
        req.setFeePeriod("2026-11");
        req.setCollectionStartDate(LocalDate.of(2026, 11, 1));
        req.setDueDate(LocalDate.of(2026, 11, 30));
        req.setTarget(target);
        return req;
    }

    @Test
    void allActiveIncludesVacantApartmentsCalculatesExactAmountsAndWritesNothingToDb() {
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(activeFeeType(2L, "Phí quản lý", "7000.00")));
        // A-101 đang có người ở (70.50 m2), A-102 đang trống nhưng active (55.25 m2); A-103 inactive đã bị F03 loại trừ
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                new BillableApartmentSnapshot("101", "A-101", new BigDecimal("70.50"), true),
                new BillableApartmentSnapshot("102", "A-102", new BigDecimal("55.25"), true)
        ));

        FeeCampaignPreviewResponse res = service.previewCampaign(
                baseRequest(2L, new CampaignTargetDto("ALL_ACTIVE", (String) null)),
                new UserPrincipal(2L, 2L, "nv", "", "NV"),
                0,
                50
        );

        assertEquals(new BigDecimal("7000.00"), res.getAppliedUnitPrice());
        assertEquals(2, res.getApartmentCount());
        // 70.50 * 7000 = 493500; 55.25 * 7000 = 386750; tổng = 880250
        assertEquals(new BigDecimal("880250"), res.getTotalAmount());
        assertEquals(2, res.getItems().size());
        assertEquals(new BigDecimal("493500"), res.getItems().get(0).getAmountDue());
        assertEquals(new BigDecimal("386750"), res.getItems().get(1).getAmountDue());

        // Tuyệt đối không ghi DB trong preview
        verifyNoInteractions(collectionCampaignRepository, feeObligationRepository);
    }

    @Test
    void halfUpRoundingRoundsHalfVndUpAndBelowHalfDown() {
        UserPrincipal bqt = new UserPrincipal(1L, 1L, "bqt", "", "BQT");
        when(feeTypeRepository.findById(1L)).thenReturn(Optional.of(activeFeeType(1L, "Phí dịch vụ", "2500.00")));
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                // 10.50 * 2501.00 = 26260.5000 -> HALF_UP = 26261
                new BillableApartmentSnapshot("1", "A-01", new BigDecimal("10.50"), true),
                // 10.01 * 2501.00 = 25035.0100 -> HALF_UP = 25035
                new BillableApartmentSnapshot("2", "A-02", new BigDecimal("10.01"), true)
        ));

        FeeCampaignPreviewRequest req = baseRequest(1L, new CampaignTargetDto("ALL_ACTIVE", (String) null));
        req.setCustomUnitPrice(new BigDecimal("2501.00"));

        FeeCampaignPreviewResponse res = service.previewCampaign(req, bqt, 0, 50);

        assertEquals(new BigDecimal("26261"), res.getItems().get(0).getAmountDue());
        assertEquals(new BigDecimal("25035"), res.getItems().get(1).getAmountDue());
        assertEquals(new BigDecimal("51296"), res.getTotalAmount());
    }

    @Test
    void paginationSlicesItemsWhilePreservingGrandApartmentCountAndTotalAmount() {
        when(feeTypeRepository.findById(1L)).thenReturn(Optional.of(activeFeeType(1L, "Phí dịch vụ", "2500.00")));
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                new BillableApartmentSnapshot("101", "A-101", new BigDecimal("40.00"), true), // 100000
                new BillableApartmentSnapshot("102", "A-102", new BigDecimal("60.00"), true), // 150000
                new BillableApartmentSnapshot("103", "A-103", new BigDecimal("80.00"), true)  // 200000
        ));

        FeeCampaignPreviewRequest req = baseRequest(1L, null);

        FeeCampaignPreviewResponse page0 = service.previewCampaign(req, null, 0, 2);
        assertEquals(3, page0.getApartmentCount());
        assertEquals(new BigDecimal("450000"), page0.getTotalAmount());
        assertEquals(2, page0.getItems().size());
        assertEquals(0, page0.getPage());
        assertEquals(2, page0.getSize());
        assertEquals(3L, page0.getTotalElements());
        assertEquals(2, page0.getTotalPages());

        FeeCampaignPreviewResponse page1 = service.previewCampaign(req, null, 1, 2);
        assertEquals(3, page1.getApartmentCount());
        assertEquals(new BigDecimal("450000"), page1.getTotalAmount());
        assertEquals(1, page1.getItems().size());
        assertEquals("A-103", page1.getItems().getFirst().getApartmentNumber());
    }

    @Test
    void oneApartmentModeHandlesActiveMissingAndInactiveApartments() {
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(activeFeeType(2L, "Phí quản lý", "7000.00")));
        when(apartmentQueryService.getActiveApartment("101"))
                .thenReturn(new BillableApartmentSnapshot("101", "A-101", new BigDecimal("70.50"), true));
        when(apartmentQueryService.getActiveApartment("999"))
                .thenThrow(new AppException("APARTMENT_NOT_FOUND", "Không tìm thấy căn hộ", HttpStatus.NOT_FOUND));
        when(apartmentQueryService.getActiveApartment("103"))
                .thenThrow(new AppException("APARTMENT_NOT_ACTIVE", "Căn hộ ngừng hoạt động", HttpStatus.UNPROCESSABLE_ENTITY));

        // 1. Căn hộ active hợp lệ
        FeeCampaignPreviewResponse ok = service.previewCampaign(
                baseRequest(2L, new CampaignTargetDto("ONE_APARTMENT", "101")), null, 0, 50);
        assertEquals(1, ok.getApartmentCount());
        assertEquals(new BigDecimal("493500"), ok.getTotalAmount());

        // 2. Thiếu apartmentId
        AppException missingId = assertThrows(AppException.class, () ->
                service.previewCampaign(baseRequest(2L, new CampaignTargetDto("ONE_APARTMENT", " ")), null, 0, 50));
        assertEquals("VALIDATION_FAILED", missingId.getErrorCode());

        // 3. Căn hộ không tồn tại -> 404 APARTMENT_NOT_FOUND
        AppException notFound = assertThrows(AppException.class, () ->
                service.previewCampaign(baseRequest(2L, new CampaignTargetDto("ONE_APARTMENT", "999")), null, 0, 50));
        assertEquals("APARTMENT_NOT_FOUND", notFound.getErrorCode());

        // 4. Căn hộ inactive -> 422 APARTMENT_NOT_ACTIVE
        AppException inactive = assertThrows(AppException.class, () ->
                service.previewCampaign(baseRequest(2L, new CampaignTargetDto("ONE_APARTMENT", "103")), null, 0, 50));
        assertEquals("APARTMENT_NOT_ACTIVE", inactive.getErrorCode());
    }

    @Test
    void enforcesRoleOnUnitPriceOverrideAndValidatesDatesAndMode() {
        when(feeTypeRepository.findById(1L)).thenReturn(Optional.of(activeFeeType(1L, "Phí dịch vụ", "2500.00")));
        UserPrincipal staff = new UserPrincipal(2L, 2L, "nv", "", "NV");

        // NV gửi đúng đơn giá mặc định (do form pre-fill) -> cho phép
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                new BillableApartmentSnapshot("101", "A-101", new BigDecimal("50.00"), true)
        ));
        FeeCampaignPreviewRequest samePriceReq = baseRequest(1L, new CampaignTargetDto("ALL_ACTIVE", (String) null));
        samePriceReq.setCustomUnitPrice(new BigDecimal("2500"));
        assertDoesNotThrow(() -> service.previewCampaign(samePriceReq, staff, 0, 50));

        // NV cố tình gửi đơn giá khác mặc định -> 403 FORBIDDEN
        FeeCampaignPreviewRequest overrideReq = baseRequest(1L, new CampaignTargetDto("ALL_ACTIVE", (String) null));
        overrideReq.setCustomUnitPrice(new BigDecimal("3000"));
        AppException forbidden = assertThrows(AppException.class,
                () -> service.previewCampaign(overrideReq, staff, 0, 50));
        assertEquals("FORBIDDEN", forbidden.getErrorCode());

        // Ngày hạn nộp trước ngày bắt đầu thu -> 400 INVALID_DUE_DATE
        FeeCampaignPreviewRequest badDates = baseRequest(1L, null);
        badDates.setCollectionStartDate(LocalDate.of(2026, 11, 20));
        badDates.setDueDate(LocalDate.of(2026, 11, 10));
        assertEquals("INVALID_DUE_DATE",
                assertThrows(AppException.class, () -> service.previewCampaign(badDates, staff, 0, 50)).getErrorCode());

        // Sai target mode -> 400 INVALID_TARGET_MODE
        FeeCampaignPreviewRequest badMode = baseRequest(1L, new CampaignTargetDto("ALL_HOUSEHOLDS", (String) null));
        assertEquals("INVALID_TARGET_MODE",
                assertThrows(AppException.class, () -> service.previewCampaign(badMode, staff, 0, 50)).getErrorCode());
    }
}
