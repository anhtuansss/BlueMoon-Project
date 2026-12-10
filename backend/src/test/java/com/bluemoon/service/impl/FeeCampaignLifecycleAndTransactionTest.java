package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CampaignTargetDto;
import com.bluemoon.dto.fee.CreateFeeCampaignRequest;
import com.bluemoon.dto.fee.FeeCampaignResponse;
import com.bluemoon.dto.fee.UpdateFeeCampaignRequest;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeType;
import com.bluemoon.entity.Payment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.repository.PaymentRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeCampaignService;
import com.bluemoon.service.FeeObligationQueryService;
import com.bluemoon.service.FeeTypeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeeCampaignLifecycleAndTransactionTest {

    @Mock FeeTypeRepository feeTypeRepository;
    @Mock FeeTypeService feeTypeService;
    @Mock CollectionCampaignRepository collectionCampaignRepository;
    @Mock FeeObligationRepository feeObligationRepository;
    @Mock FeeObligationQueryService feeObligationQueryService;
    @Mock ApartmentQueryService apartmentQueryService;
    @Mock PaymentRepository paymentRepository;

    @InjectMocks FeeCampaignServiceImpl service;

    @org.junit.jupiter.api.BeforeEach
    void everyApartmentHasAHouseholdInThePeriod() {
        lenient().when(apartmentQueryService.findHouseholdIdForPeriod(any(), any())).thenReturn(Optional.of(1L));
    }

    private static FeeType managementFeeType() {
        FeeType ft = new FeeType();
        ft.setId(2L);
        ft.setName("Phí quản lý");
        ft.setDefaultUnitPrice(new BigDecimal("7000.00"));
        ft.setUnit("VND/m2/tháng");
        ft.setIsActive(true);
        return ft;
    }

    private static CreateFeeCampaignRequest sampleCreateRequest() {
        CreateFeeCampaignRequest req = new CreateFeeCampaignRequest();
        req.setFeeTypeId(2L);
        req.setCampaignName("Phí quản lý tháng 11/2026");
        req.setFeePeriod("2026-11");
        req.setCollectionStartDate(LocalDate.of(2026, 11, 1));
        req.setDueDate(LocalDate.of(2026, 11, 30));
        req.setDescription("Đợt thu định kỳ tháng 11");
        req.setTarget(new CampaignTargetDto("ALL_ACTIVE", (String) null));
        return req;
    }

    @Test
    void createCampaignSnapshotsAreaUnitPriceAndAmountAtomically() {
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(managementFeeType()));
        when(collectionCampaignRepository.existsByFeeTypeIdAndCyclePeriod(2L, "2026-11")).thenReturn(false);
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                new BillableApartmentSnapshot("101", "A-101", new BigDecimal("70.50"), true),
                new BillableApartmentSnapshot("102", "A-102", new BigDecimal("55.25"), true)
        ));
        when(collectionCampaignRepository.saveAndFlush(any(CollectionCampaign.class))).thenAnswer(inv -> {
            CollectionCampaign c = inv.getArgument(0);
            c.setId(10L);
            return c;
        });

        UserPrincipal staff = new UserPrincipal(2L, 2L, "nv", "", "NV");
        FeeCampaignResponse res = service.createCampaign(sampleCreateRequest(), staff);

        assertEquals(10L, res.getId());
        assertEquals("ACTIVE", res.getStatus());
        assertEquals(2, res.getTotalApartments());
        assertEquals(new BigDecimal("880250"), res.getTotalAmount());
        assertEquals(2L, res.getCreatedByAccountId());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FeeObligation>> captor = ArgumentCaptor.forClass(List.class);
        verify(feeObligationRepository).saveAllAndFlush(captor.capture());

        List<FeeObligation> savedObligations = captor.getValue();
        assertEquals(2, savedObligations.size());

        FeeObligation first = savedObligations.get(0);
        assertEquals(10L, first.getCampaignId());
        assertEquals(101L, first.getApartmentId());
        assertEquals(new BigDecimal("70.50"), first.getAreaSnapshot());
        assertEquals(new BigDecimal("7000.00"), first.getUnitPriceSnapshot());
        assertEquals(new BigDecimal("493500"), first.getAmountDue());
        assertEquals(FeeObligation.PaymentStatus.UNPAID, first.getPaymentStatus());
    }

    @Test
    void createCampaignBlocksDuplicatePeriodEvenWhenExistingCampaignWasCancelledOrConcurrent() {
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(managementFeeType()));
        // Kể cả đợt thu cũ ở trạng thái CANCELLED, existsByFeeTypeIdAndCyclePeriod vẫn trả true
        when(collectionCampaignRepository.existsByFeeTypeIdAndCyclePeriod(2L, "2026-11")).thenReturn(true);

        AppException dup = assertThrows(AppException.class,
                () -> service.createCampaign(sampleCreateRequest(), new UserPrincipal(1L, 1L, "bqt", "", "BQT")));
        assertEquals("DUPLICATE_FEE_CAMPAIGN", dup.getErrorCode());
        verify(collectionCampaignRepository, never()).saveAndFlush(any());

        // Kiểm tra trường hợp race condition đồng thời ở tầng CSDL (uq_campaign_fee_type_period)
        when(collectionCampaignRepository.existsByFeeTypeIdAndCyclePeriod(2L, "2026-11")).thenReturn(false);
        when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of(
                new BillableApartmentSnapshot("101", "A-101", new BigDecimal("70.50"), true)
        ));
        when(collectionCampaignRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("uq_campaign_fee_type_period"));

        AppException raceDup = assertThrows(AppException.class,
                () -> service.createCampaign(sampleCreateRequest(), new UserPrincipal(1L, 1L, "bqt", "", "BQT")));
        assertEquals("DUPLICATE_FEE_CAMPAIGN", raceDup.getErrorCode());
        verify(feeObligationRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void rollsBackEntireTransactionWhenSavingObligationsFailsMidway() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(RollbackTestConfig.class)) {
            FeeCampaignService transactionalService = ctx.getBean(FeeCampaignService.class);
            TrackingTransactionManager txManager = ctx.getBean(TrackingTransactionManager.class);
            List<CollectionCampaign> committedCampaignStore = RollbackTestConfig.committedCampaigns;
            committedCampaignStore.clear();

            RuntimeException ex = assertThrows(RuntimeException.class, () ->
                    transactionalService.createCampaign(sampleCreateRequest(), new UserPrincipal(1L, 1L, "bqt", "", "BQT")));
            assertTrue(ex.getMessage().contains("Simulated DB failure"));

            // Xác nhận Spring Transaction Manager thực sự gọi rollback chứ không commit
            assertTrue(txManager.rolledBack.get(), "Transaction phải được rollback khi lưu FeeObligation lỗi");
            assertFalse(txManager.committed.get(), "Transaction tuyệt đối không được commit khi lỗi giữa chừng");
            assertTrue(committedCampaignStore.isEmpty(), "Không được để sót CollectionCampaign mồ côi sau rollback");
        }
    }

    @Test
    void updateCampaignAllowsMetadataChangesAndRejectsImmutableFieldsOrCancelledState() {
        CollectionCampaign active = new CollectionCampaign();
        active.setId(5L);
        active.setFeeTypeId(2L);
        active.setTitle("Tên cũ");
        active.setCyclePeriod("2026-11");
        active.setAppliedUnitPrice(new BigDecimal("7000.00"));
        active.setStartDate(LocalDate.of(2026, 11, 1));
        active.setDueDate(LocalDate.of(2026, 11, 25));
        active.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);

        when(collectionCampaignRepository.findById(5L)).thenReturn(Optional.of(active));
        when(collectionCampaignRepository.save(any(CollectionCampaign.class))).thenAnswer(inv -> inv.getArgument(0));
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(managementFeeType()));
        when(feeObligationRepository.findByCampaignId(5L)).thenReturn(List.of());

        UpdateFeeCampaignRequest validUpdate = new UpdateFeeCampaignRequest();
        validUpdate.setCampaignName("Tên mới đã cập nhật");
        validUpdate.setDueDate(LocalDate.of(2026, 11, 30));
        validUpdate.setDescription("Gia hạn thêm 5 ngày");

        FeeCampaignResponse updated = service.updateCampaign(5L, validUpdate);
        assertEquals("Tên mới đã cập nhật", updated.getCampaignName());
        assertEquals(LocalDate.of(2026, 11, 30), updated.getDueDate());
        assertEquals("Gia hạn thêm 5 ngày", updated.getDescription());
        assertEquals(new BigDecimal("7000.00"), updated.getAppliedUnitPrice());

        // Cố tình sửa đơn giá hoặc kỳ thu -> bị từ chối 400 IMMUTABLE_FIELD_UPDATE_FORBIDDEN
        UpdateFeeCampaignRequest illegalUpdate = new UpdateFeeCampaignRequest();
        illegalUpdate.setAppliedUnitPrice(new BigDecimal("9000.00"));
        AppException immutableEx = assertThrows(AppException.class, () -> service.updateCampaign(5L, illegalUpdate));
        assertEquals("IMMUTABLE_FIELD_UPDATE_FORBIDDEN", immutableEx.getErrorCode());

        // Cố tình sửa đợt thu đã hủy -> 409 INVALID_CAMPAIGN_STATE
        active.setStatus(CollectionCampaign.CampaignStatus.CANCELLED);
        AppException stateEx = assertThrows(AppException.class, () -> service.updateCampaign(5L, validUpdate));
        assertEquals("INVALID_CAMPAIGN_STATE", stateEx.getErrorCode());
    }

    @Test
    void cancelCampaignCancelsObligationsWithoutDeleteAndBlocksWhenConfirmedPaymentExists() {
        CollectionCampaign camp = new CollectionCampaign();
        camp.setId(8L);
        camp.setFeeTypeId(2L);
        camp.setTitle("Phí tháng 11");
        camp.setCyclePeriod("2026-11");
        camp.setAppliedUnitPrice(new BigDecimal("7000.00"));
        camp.setStartDate(LocalDate.of(2026, 11, 1));
        camp.setDueDate(LocalDate.of(2026, 11, 30));
        camp.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);

        FeeObligation ob1 = new FeeObligation();
        ob1.setId(100L);
        ob1.setCampaignId(8L);
        ob1.setApartmentId(101L);
        ob1.setAmountDue(new BigDecimal("493500"));
        ob1.setPaymentStatus(FeeObligation.PaymentStatus.UNPAID);

        when(collectionCampaignRepository.findById(8L)).thenReturn(Optional.of(camp));
        when(feeObligationRepository.findByCampaignId(8L)).thenReturn(List.of(ob1));

        // 1. Chặn hủy nếu đã có Payment CONFIRMED
        when(paymentRepository.findFirstByObligationIdAndPaymentStatus(100L, Payment.PaymentStatus.CONFIRMED))
                .thenReturn(Optional.of(new Payment()));
        AppException blocked = assertThrows(AppException.class, () -> service.cancelCampaign(8L, 1L));
        assertEquals("CAMPAIGN_HAS_CONFIRMED_PAYMENT", blocked.getErrorCode());

        // 2. Cho phép hủy khi chưa có giao dịch CONFIRMED (giữ lịch sử, không xóa vật lý)
        when(paymentRepository.findFirstByObligationIdAndPaymentStatus(100L, Payment.PaymentStatus.CONFIRMED))
                .thenReturn(Optional.empty());
        when(collectionCampaignRepository.save(any(CollectionCampaign.class))).thenAnswer(inv -> inv.getArgument(0));
        when(feeTypeRepository.findById(2L)).thenReturn(Optional.of(managementFeeType()));

        FeeCampaignResponse cancelled = service.cancelCampaign(8L, 1L);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals(FeeObligation.PaymentStatus.CANCELLED, ob1.getPaymentStatus());
        verify(collectionCampaignRepository, never()).delete(any());
        verify(feeObligationRepository, never()).deleteAll(any());
    }

    @Test
    void residentCanOnlyViewCampaignsRelevantToCurrentApartment() {
        UserPrincipal resident = new UserPrincipal(3L, 3L, "cudan", "", "RESIDENT");
        when(apartmentQueryService.getCurrentApartmentForAccount(3L))
                .thenReturn(new ResidentApartmentScope(3L, 3L, 101L, 7L));

        CollectionCampaign otherCampaign = new CollectionCampaign();
        otherCampaign.setId(99L);
        otherCampaign.setFeeTypeId(2L);
        otherCampaign.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);
        when(collectionCampaignRepository.findById(99L)).thenReturn(Optional.of(otherCampaign));
        when(feeObligationRepository.findByCampaignIdAndHouseholdId(99L, 7L)).thenReturn(Optional.empty());

        AppException forbidden = assertThrows(AppException.class, () -> service.getCampaignById(resident, 99L));
        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN", forbidden.getErrorCode());

        // Danh sách đợt thu trả rỗng nếu căn hộ cư dân chưa có nghĩa vụ nào
        when(feeObligationRepository.findByHouseholdId(7L)).thenReturn(List.of());
        PageResponse<FeeCampaignResponse> page = service.getCampaignsForViewer(resident, null, null, null, 0, 20);
        assertTrue(page.items().isEmpty());
    }

    static class TrackingTransactionManager extends AbstractPlatformTransactionManager {
        final AtomicBoolean committed = new AtomicBoolean(false);
        final AtomicBoolean rolledBack = new AtomicBoolean(false);
        final Runnable onCommit;
        final Runnable onRollback;

        TrackingTransactionManager(Runnable onCommit, Runnable onRollback) {
            this.onCommit = onCommit;
            this.onRollback = onRollback;
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            committed.set(false);
            rolledBack.set(false);
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            committed.set(true);
            onCommit.run();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rolledBack.set(true);
            onRollback.run();
        }
    }

    @Configuration
    @EnableTransactionManagement
    static class RollbackTestConfig {
        static final List<CollectionCampaign> stagedCampaigns = new ArrayList<>();
        static final List<CollectionCampaign> committedCampaigns = new ArrayList<>();

        @Bean
        PlatformTransactionManager transactionManager() {
            return new TrackingTransactionManager(
                    () -> {
                        committedCampaigns.addAll(stagedCampaigns);
                        stagedCampaigns.clear();
                    },
                    stagedCampaigns::clear
            );
        }

        @Bean
        FeeCampaignService feeCampaignService() {
            FeeTypeRepository ftRepo = mock(FeeTypeRepository.class);
            FeeTypeService ftService = mock(FeeTypeService.class);
            CollectionCampaignRepository campRepo = mock(CollectionCampaignRepository.class);
            FeeObligationRepository obRepo = mock(FeeObligationRepository.class);
            FeeObligationQueryService obQuery = mock(FeeObligationQueryService.class);
            ApartmentQueryService aptQuery = mock(ApartmentQueryService.class);
            PaymentRepository payRepo = mock(PaymentRepository.class);

            when(ftRepo.findById(2L)).thenReturn(Optional.of(managementFeeType()));
            when(campRepo.existsByFeeTypeIdAndCyclePeriod(2L, "2026-11")).thenReturn(false);
            when(aptQuery.findHouseholdIdForPeriod(any(), any())).thenReturn(Optional.of(1L));
            when(aptQuery.findAllActiveApartments()).thenReturn(List.of(
                    new BillableApartmentSnapshot("101", "A-101", new BigDecimal("70.50"), true)
            ));
            when(campRepo.saveAndFlush(any(CollectionCampaign.class))).thenAnswer(inv -> {
                CollectionCampaign c = inv.getArgument(0);
                c.setId(50L);
                stagedCampaigns.add(c);
                return c;
            });
            when(obRepo.saveAllAndFlush(any())).thenThrow(new DataIntegrityViolationException("Simulated DB failure on FeeObligation"));

            return new FeeCampaignServiceImpl(ftRepo, ftService, campRepo, obRepo, obQuery, aptQuery, payRepo);
        }
    }
}
