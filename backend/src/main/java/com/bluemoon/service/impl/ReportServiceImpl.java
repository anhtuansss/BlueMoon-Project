package com.bluemoon.service.impl;

import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.report.*;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeType;
import com.bluemoon.entity.Payment;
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
import com.bluemoon.service.ReportService;
import com.bluemoon.service.ResidentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Triển khai Module F07 — Tra cứu và thống kê (Long).
 * Bám sát API_CONTRACT.md §4.4 & §5:
 * - Không sửa dữ liệu nghiệp vụ.
 * - Truy cập căn hộ/cư dân qua service nội bộ của F03, truy cập thanh toán qua PaymentService của F06.
 * - Loại bỏ đợt thu/nghĩa vụ CANCELLED khỏi totalDue; loại bỏ giao dịch REVERSED khỏi totalCollected và donationTotalReceived.
 * - Suy diễn động trạng thái OVERDUE khi UNPAID và quá dueDate.
 */
@Service
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_RATE = new BigDecimal("0.00");

    private final CollectionCampaignRepository collectionCampaignRepository;
    private final FeeObligationRepository feeObligationRepository;
    private final FeeTypeRepository feeTypeRepository;
    private final DonationCampaignRepository donationCampaignRepository;
    private final PaymentService paymentService;
    private final ApartmentQueryService apartmentQueryService;
    private final ApartmentService apartmentService;
    private final ResidentService residentService;
    private final HouseholdRepository householdRepository;

    public ReportServiceImpl(CollectionCampaignRepository collectionCampaignRepository,
                             FeeObligationRepository feeObligationRepository,
                             FeeTypeRepository feeTypeRepository,
                             DonationCampaignRepository donationCampaignRepository,
                             PaymentService paymentService,
                             ApartmentQueryService apartmentQueryService,
                             ApartmentService apartmentService,
                             ResidentService residentService,
                             HouseholdRepository householdRepository) {
        this.collectionCampaignRepository = collectionCampaignRepository;
        this.feeObligationRepository = feeObligationRepository;
        this.feeTypeRepository = feeTypeRepository;
        this.donationCampaignRepository = donationCampaignRepository;
        this.paymentService = paymentService;
        this.apartmentQueryService = apartmentQueryService;
        this.apartmentService = apartmentService;
        this.residentService = residentService;
        this.householdRepository = householdRepository;
    }

    @Override
    public DashboardReportResponse getDashboardReport(UserPrincipal viewer, String feePeriod) {
        String normalizedPeriod = normalizeFeePeriod(feePeriod);
        LocalDate today = LocalDate.now();

        Map<Long, ApartmentInfo> apartmentMap = loadAllApartmentsMap();
        long totalApartments = apartmentMap.size();
        long activeApartments = apartmentMap.values().stream().filter(ApartmentInfo::active).count();
        if (totalApartments == 0) {
            List<BillableApartmentSnapshot> activeList = apartmentQueryService.findAllActiveApartments();
            activeApartments = activeList.size();
            totalApartments = activeApartments;
            for (BillableApartmentSnapshot s : activeList) {
                apartmentMap.put(Long.valueOf(s.getApartmentId()), new ApartmentInfo(s.getApartmentNumber(), true));
            }
        }
        long inactiveApartments = Math.max(0L, totalApartments - activeApartments);

        PageResponse<?> residentPage = residentService.getResidents(null, 0, 1);
        long totalResidents = residentPage != null ? residentPage.totalElements() : 0L;

        List<CollectionCampaign> allCampaigns = collectionCampaignRepository.findAll();
        Map<Long, CollectionCampaign> campaignMap = allCampaigns.stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity(), (a, b) -> a));
        Map<Long, String> feeTypeNames = loadFeeTypeNames();

        long openCampaignCount = allCampaigns.stream()
                .filter(c -> c.getStatus() == CollectionCampaign.CampaignStatus.ACTIVE)
                .filter(c -> normalizedPeriod == null || normalizedPeriod.equals(c.getCyclePeriod()))
                .count();

        List<DonationCampaign> allDonations = donationCampaignRepository.findAll();
        long activeDonationCampaignCount = allDonations.stream()
                .filter(d -> d.getStatus() == DonationCampaign.DonationStatus.ACTIVE)
                .count();

        List<FeeObligation> allObligations = feeObligationRepository.findAll();
        List<PaymentResponse> allPayments = safeList(paymentService.getAllPayments(null, null, null, null));

        List<FeeObligation> kpiObligations = allObligations.stream()
                .filter(o -> {
                    if (normalizedPeriod == null) {
                        return true;
                    }
                    CollectionCampaign c = campaignMap.get(o.getCampaignId());
                    return c != null && normalizedPeriod.equals(c.getCyclePeriod());
                })
                .toList();

        DashboardKpiSummaryDto mandatorySummary = computeMandatoryKpi(kpiObligations, campaignMap, allPayments, today);

        List<PaymentResponse> confirmedDonations = allPayments.stream()
                .filter(p -> p.getDonationCampaignId() != null)
                .filter(this::isConfirmedPayment)
                .toList();

        BigDecimal donationTotalReceived = sumPaymentAmounts(confirmedDonations);
        long donationParticipantCount = confirmedDonations.stream()
                .map(PaymentResponse::getApartmentId)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        List<PeriodFeeBreakdownDto> byPeriod = buildPeriodBreakdowns(allCampaigns, allObligations, allPayments);
        List<CampaignFeeBreakdownDto> recentCampaigns = buildCampaignBreakdowns(
                allCampaigns, allObligations, allPayments, feeTypeNames, today
        ).stream().limit(6).toList();

        return new DashboardReportResponse(
                totalApartments,
                activeApartments,
                inactiveApartments,
                totalResidents,
                openCampaignCount,
                activeDonationCampaignCount,
                mandatorySummary,
                donationTotalReceived,
                donationParticipantCount,
                byPeriod,
                recentCampaigns
        );
    }

    @Override
    public MandatoryFeeSummaryReportResponse getMandatoryFeeSummary(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            Long campaignId,
            Long apartmentId,
            String campaignStatus
    ) {
        LocalDate today = LocalDate.now();
        List<CollectionCampaign> filteredCampaigns = filterCampaigns(feePeriod, feeTypeId, campaignId, campaignStatus);

        Map<Long, CollectionCampaign> filteredCampaignMap = filteredCampaigns.stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity(), (a, b) -> a));

        List<FeeObligation> filteredObligations = feeObligationRepository.findAll().stream()
                .filter(o -> filteredCampaignMap.containsKey(o.getCampaignId()))
                .filter(o -> apartmentId == null || apartmentId.equals(o.getApartmentId()))
                .toList();

        List<PaymentResponse> payments = safeList(paymentService.getAllPayments(null, apartmentId, null, null));
        Map<Long, String> feeTypeNames = loadFeeTypeNames();
        Map<Long, ApartmentInfo> apartmentMap = loadAllApartmentsMap();

        DashboardKpiSummaryDto kpi = computeMandatoryKpi(filteredObligations, filteredCampaignMap, payments, today);
        List<PeriodFeeBreakdownDto> byPeriod = buildPeriodBreakdowns(filteredCampaigns, filteredObligations, payments);
        List<CampaignFeeBreakdownDto> byCampaign = buildCampaignBreakdowns(
                filteredCampaigns, filteredObligations, payments, feeTypeNames, today
        );
        List<ApartmentFeeBreakdownDto> byApartment = buildApartmentBreakdowns(
                filteredObligations, filteredCampaignMap, payments, apartmentMap, today
        );

        return new MandatoryFeeSummaryReportResponse(
                kpi.totalDue(),
                kpi.totalCollected(),
                kpi.outstanding(),
                kpi.collectionRate(),
                kpi.paidCount(),
                kpi.unpaidCount(),
                kpi.overdueCount(),
                kpi.cancelledCount(),
                byPeriod,
                byCampaign,
                byApartment
        );
    }

    @Override
    public FeeReportExportData getFeeReportExportData(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            String campaignStatus
    ) {
        // Tổng lấy nguyên từ thống kê để file xuất luôn khớp số trên trang Thống kê.
        MandatoryFeeSummaryReportResponse summary =
                getMandatoryFeeSummary(viewer, feePeriod, feeTypeId, null, null, campaignStatus);

        Set<Long> campaignIds = filterCampaigns(feePeriod, feeTypeId, null, campaignStatus).stream()
                .map(CollectionCampaign::getId)
                .collect(Collectors.toSet());
        List<FeeObligation> obligations = feeObligationRepository.findAll().stream()
                .filter(o -> campaignIds.contains(o.getCampaignId()))
                .toList();
        Map<Long, Long> householdByObligation = new HashMap<>();
        obligations.forEach(o -> householdByObligation.put(o.getId(), o.getHouseholdId()));
        Map<Long, String> householdNames = householdRepository.findAll().stream()
                .collect(Collectors.toMap(h -> h.getHouseholdId(), h -> h.getHouseholdName(), (a, b) -> a));

        List<PaymentResponse> payments = safeList(paymentService.getAllPayments(null, null, null, null));
        List<FeeReportExportData.Row> rows = mapObligationReportItems(obligations, payments).stream()
                .map(item -> new FeeReportExportData.Row(
                        householdNames.get(householdByObligation.get(item.id())),
                        item.apartmentNumber(),
                        item.feeTypeName(),
                        item.feePeriod(),
                        item.amountDue(),
                        item.paymentStatus(),
                        item.paidAt()
                ))
                .toList();

        return new FeeReportExportData(rows, summary.totalDue(), summary.totalCollected(), summary.outstanding());
    }

    @Override
    public PageResponse<FeeObligationReportItemDto> getMandatoryFeeObligations(
            UserPrincipal viewer,
            String feePeriod,
            Long feeTypeId,
            Long campaignId,
            Long apartmentId,
            String paymentStatus,
            String keyword,
            int page,
            int size
    ) {
        String normalizedPeriod = normalizeFeePeriod(feePeriod);
        FeeObligation.PaymentStatus statusFilter = parseObligationStatus(paymentStatus);
        String kw = keyword != null && !keyword.isBlank() ? keyword.trim().toLowerCase(Locale.ROOT) : null;

        List<FeeObligation> obligations;
        if (campaignId != null && apartmentId != null) {
            obligations = feeObligationRepository.findByCampaignIdAndApartmentId(campaignId, apartmentId)
                    .map(List::of)
                    .orElse(List.of());
        } else if (campaignId != null) {
            obligations = feeObligationRepository.findByCampaignId(campaignId);
        } else if (apartmentId != null) {
            obligations = feeObligationRepository.findByApartmentId(apartmentId);
        } else {
            obligations = feeObligationRepository.findAll();
        }

        List<PaymentResponse> payments = safeList(paymentService.getAllPayments(null, apartmentId, null, null));
        List<FeeObligationReportItemDto> items = mapObligationReportItems(obligations, payments)
                .stream()
                .filter(item -> normalizedPeriod == null || normalizedPeriod.equals(item.feePeriod()))
                .filter(item -> feeTypeId == null || feeTypeId.equals(item.feeTypeId()))
                .filter(item -> statusFilter == null || statusFilter.name().equalsIgnoreCase(item.paymentStatus()))
                .filter(item -> kw == null || matchesObligationKeyword(item, kw))
                .toList();

        return paginate(items, page, size);
    }

    @Override
    public PageResponse<PaymentReportItemDto> getPaymentsReport(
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
    ) {
        String normalizedPeriod = normalizeFeePeriod(feePeriod);
        String normalizedType = parsePaymentType(paymentType);
        Payment.PaymentMethod methodFilter = parsePaymentMethod(paymentMethod);
        Payment.PaymentStatus statusFilter = parsePaymentRecordStatus(paymentStatus);
        DateRange dateRange = parseDateRange(fromDate, toDate);

        List<PaymentResponse> rawPayments = safeList(
                paymentService.getAllPayments(null, apartmentId, null, donationCampaignId)
        );
        List<PaymentReportItemDto> enriched = enrichPaymentItems(rawPayments).stream()
                .filter(p -> campaignId == null || campaignId.equals(p.campaignId()))
                .filter(p -> feeTypeId == null || feeTypeId.equals(p.feeTypeId()))
                .filter(p -> normalizedPeriod == null || normalizedPeriod.equals(p.feePeriod()))
                .filter(p -> donationCampaignId == null || donationCampaignId.equals(p.donationCampaignId()))
                .filter(p -> normalizedType == null || normalizedType.equalsIgnoreCase(p.paymentType()))
                .filter(p -> methodFilter == null || methodFilter.name().equalsIgnoreCase(p.paymentMethod()))
                .filter(p -> statusFilter == null || statusFilter.name().equalsIgnoreCase(p.paymentStatus()))
                .filter(p -> dateRange.contains(p.paidAt()))
                .toList();

        return paginate(enriched, page, size);
    }

    @Override
    public DonationSummaryReportResponse getDonationSummary(
            UserPrincipal viewer,
            String status,
            Long donationCampaignId
    ) {
        DonationCampaign.DonationStatus statusFilter = parseDonationStatus(status);

        List<DonationCampaign> campaigns = donationCampaignRepository.findAll().stream()
                .filter(c -> statusFilter == null || statusFilter == c.getStatus())
                .filter(c -> donationCampaignId == null || donationCampaignId.equals(c.getId()))
                .sorted(Comparator.comparing(DonationCampaign::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        Set<Long> campaignIds = campaigns.stream().map(DonationCampaign::getId).collect(Collectors.toSet());
        List<PaymentResponse> allDonationPayments = safeList(
                paymentService.getAllPayments(null, null, null, donationCampaignId)
        ).stream()
                .filter(p -> p.getDonationCampaignId() != null && campaignIds.contains(p.getDonationCampaignId()))
                .filter(this::isConfirmedPayment)
                .toList();

        Map<Long, List<PaymentResponse>> paymentsByDonation = allDonationPayments.stream()
                .collect(Collectors.groupingBy(PaymentResponse::getDonationCampaignId));

        BigDecimal totalTargetAmount = campaigns.stream()
                .filter(c -> c.getStatus() != DonationCampaign.DonationStatus.CANCELLED)
                .map(DonationCampaign::getTargetAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal donationTotalReceived = sumPaymentAmounts(allDonationPayments);
        long donationParticipantCount = allDonationPayments.stream()
                .map(PaymentResponse::getApartmentId)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        List<DonationCampaignReportItemDto> items = campaigns.stream().map(c -> {
            List<PaymentResponse> cp = paymentsByDonation.getOrDefault(c.getId(), List.of());
            BigDecimal received = sumPaymentAmounts(cp);
            long participants = cp.stream()
                    .map(PaymentResponse::getApartmentId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .count();
            BigDecimal progress = (c.getTargetAmount() != null && c.getTargetAmount().compareTo(BigDecimal.ZERO) > 0)
                    ? calculateRate(received, c.getTargetAmount())
                    : null;
            return new DonationCampaignReportItemDto(
                    c.getId(),
                    c.getTitle(),
                    c.getStatus().name(),
                    c.getStartDate(),
                    c.getEndDate(),
                    c.getTargetAmount(),
                    received,
                    participants,
                    progress
            );
        }).toList();

        return new DonationSummaryReportResponse(
                campaigns.size(),
                totalTargetAmount,
                donationTotalReceived,
                donationParticipantCount,
                items
        );
    }

    @Override
    public PageResponse<PaymentReportItemDto> getDonationCampaignPayments(
            UserPrincipal viewer,
            Long donationCampaignId,
            Long apartmentId,
            String paymentMethod,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    ) {
        donationCampaignRepository.findById(donationCampaignId)
                .orElseThrow(() -> new AppException("DONATION_CAMPAIGN_NOT_FOUND",
                        "Không tìm thấy đợt đóng góp tự nguyện", HttpStatus.NOT_FOUND));

        Payment.PaymentMethod methodFilter = parsePaymentMethod(paymentMethod);
        Payment.PaymentStatus statusFilter = parsePaymentRecordStatus(paymentStatus);
        DateRange dateRange = parseDateRange(fromDate, toDate);

        List<PaymentResponse> rawPayments = safeList(
                paymentService.getAllPayments(null, apartmentId, null, donationCampaignId)
        );
        List<PaymentReportItemDto> items = enrichPaymentItems(rawPayments).stream()
                .filter(p -> donationCampaignId.equals(p.donationCampaignId()))
                .filter(p -> apartmentId == null || apartmentId.equals(p.apartmentId()))
                .filter(p -> methodFilter == null || methodFilter.name().equalsIgnoreCase(p.paymentMethod()))
                .filter(p -> statusFilter == null || statusFilter.name().equalsIgnoreCase(p.paymentStatus()))
                .filter(p -> dateRange.contains(p.paidAt()))
                .toList();

        return paginate(items, page, size);
    }

    @Override
    public MyFinancialSummaryResponse getMyFinancialSummary(UserPrincipal viewer, Long requestedApartmentId) {
        Long myApartmentId = resolveResidentApartmentOrVerify(viewer, requestedApartmentId);
        if (myApartmentId == null) {
            return new MyFinancialSummaryResponse(
                    null, null,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    0, 0, 0, 0,
                    BigDecimal.ZERO, 0
            );
        }

        Map<Long, ApartmentInfo> apartmentMap = loadAllApartmentsMap();
        String apartmentNumber = Optional.ofNullable(apartmentMap.get(myApartmentId))
                .map(ApartmentInfo::number)
                .orElseGet(() -> findActiveApartmentNumber(myApartmentId));

        List<FeeObligation> obligations = residentObligations(viewer, myApartmentId);
        Set<Long> campaignIds =obligations.stream().map(FeeObligation::getCampaignId).collect(Collectors.toSet());
        Map<Long, CollectionCampaign> campaignMap = collectionCampaignRepository.findAllById(campaignIds).stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity()));

        List<PaymentResponse> myPayments = safeList(
                paymentService.getAllPayments(viewer, myApartmentId, null, null)
        );

        DashboardKpiSummaryDto kpi = computeMandatoryKpi(obligations, campaignMap, myPayments, LocalDate.now());

        List<PaymentResponse> confirmedDonations = myPayments.stream()
                .filter(p -> p.getDonationCampaignId() != null)
                .filter(this::isConfirmedPayment)
                .toList();

        BigDecimal donationTotalContributed = sumPaymentAmounts(confirmedDonations);
        long participatedCampaigns = confirmedDonations.stream()
                .map(PaymentResponse::getDonationCampaignId)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        return new MyFinancialSummaryResponse(
                myApartmentId,
                apartmentNumber,
                kpi.totalDue(),
                kpi.totalCollected(),
                kpi.outstanding(),
                kpi.paidCount(),
                kpi.unpaidCount(),
                kpi.overdueCount(),
                kpi.cancelledCount(),
                donationTotalContributed,
                participatedCampaigns
        );
    }

    @Override
    public PageResponse<FeeObligationReportItemDto> getMyFeeObligations(
            UserPrincipal viewer,
            Long requestedApartmentId,
            String feePeriod,
            Long feeTypeId,
            String paymentStatus,
            int page,
            int size
    ) {
        String normalizedPeriod = normalizeFeePeriod(feePeriod);
        FeeObligation.PaymentStatus statusFilter = parseObligationStatus(paymentStatus);
        Long myApartmentId = resolveResidentApartmentOrVerify(viewer, requestedApartmentId);
        if (myApartmentId == null) {
            return emptyPage(page, size);
        }

        List<FeeObligation> obligations = residentObligations(viewer, myApartmentId);
        List<PaymentResponse> payments =safeList(paymentService.getAllPayments(viewer, myApartmentId, null, null));

        List<FeeObligationReportItemDto> items = mapObligationReportItems(obligations, payments).stream()
                .filter(item -> normalizedPeriod == null || normalizedPeriod.equals(item.feePeriod()))
                .filter(item -> feeTypeId == null || feeTypeId.equals(item.feeTypeId()))
                .filter(item -> statusFilter == null || statusFilter.name().equalsIgnoreCase(item.paymentStatus()))
                .toList();

        return paginate(items, page, size);
    }

    @Override
    public PageResponse<PaymentReportItemDto> getMyPayments(
            UserPrincipal viewer,
            Long requestedApartmentId,
            String paymentType,
            String paymentMethod,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    ) {
        String normalizedType = parsePaymentType(paymentType);
        Payment.PaymentMethod methodFilter = parsePaymentMethod(paymentMethod);
        Payment.PaymentStatus statusFilter = parsePaymentRecordStatus(paymentStatus);
        DateRange dateRange = parseDateRange(fromDate, toDate);

        Long myApartmentId = resolveResidentApartmentOrVerify(viewer, requestedApartmentId);
        if (myApartmentId == null) {
            return emptyPage(page, size);
        }

        List<PaymentResponse> rawPayments = safeList(
                paymentService.getAllPayments(viewer, myApartmentId, null, null)
        );
        List<PaymentReportItemDto> items = enrichPaymentItems(rawPayments).stream()
                .filter(p -> myApartmentId.equals(p.apartmentId()))
                .filter(p -> normalizedType == null || normalizedType.equalsIgnoreCase(p.paymentType()))
                .filter(p -> methodFilter == null || methodFilter.name().equalsIgnoreCase(p.paymentMethod()))
                .filter(p -> statusFilter == null || statusFilter.name().equalsIgnoreCase(p.paymentStatus()))
                .filter(p -> dateRange.contains(p.paidAt()))
                .toList();

        return paginate(items, page, size);
    }

    @Override
    public PageResponse<PaymentReportItemDto> getMyDonations(
            UserPrincipal viewer,
            Long requestedApartmentId,
            Long donationCampaignId,
            String paymentStatus,
            String fromDate,
            String toDate,
            int page,
            int size
    ) {
        Payment.PaymentStatus statusFilter = parsePaymentRecordStatus(paymentStatus);
        DateRange dateRange = parseDateRange(fromDate, toDate);

        Long myApartmentId = resolveResidentApartmentOrVerify(viewer, requestedApartmentId);
        if (myApartmentId == null) {
            return emptyPage(page, size);
        }

        List<PaymentResponse> rawPayments = safeList(
                paymentService.getAllPayments(viewer, myApartmentId, null, donationCampaignId)
        );
        List<PaymentReportItemDto> items = enrichPaymentItems(rawPayments).stream()
                .filter(p -> myApartmentId.equals(p.apartmentId()))
                .filter(p -> p.donationCampaignId() != null)
                .filter(p -> donationCampaignId == null || donationCampaignId.equals(p.donationCampaignId()))
                .filter(p -> statusFilter == null || statusFilter.name().equalsIgnoreCase(p.paymentStatus()))
                .filter(p -> dateRange.contains(p.paidAt()))
                .toList();

        return paginate(items, page, size);
    }

    // ==================== Helpers tổng hợp & ánh xạ ====================

    private Long resolveResidentApartmentOrVerify(UserPrincipal viewer, Long requestedApartmentId) {
        if (viewer == null || viewer.getAccountId() == null) {
            throw new AppException("UNAUTHORIZED", "Chưa đăng nhập", HttpStatus.UNAUTHORIZED);
        }
        ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
        Long currentApartmentId = scope != null ? scope.getApartmentId() : null;
        if (requestedApartmentId != null && !Objects.equals(requestedApartmentId, currentApartmentId)) {
            throw new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                    "Cư dân chỉ được truy cập dữ liệu tài chính thuộc căn hộ hiện tại của mình",
                    HttpStatus.FORBIDDEN);
        }
        return currentApartmentId;
    }

    /** Công nợ của cư dân tính theo hộ gia đình hiện tại, không lẫn khoản của hộ cũ ở cùng căn hộ. */
    private List<FeeObligation> residentObligations(UserPrincipal viewer, Long apartmentId) {
        ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
        Long householdId = scope != null ? scope.getHouseholdId() : null;
        return householdId != null
                ? feeObligationRepository.findByHouseholdId(householdId)
                : feeObligationRepository.findByApartmentId(apartmentId);
    }

    private DashboardKpiSummaryDto computeMandatoryKpi(
            List<FeeObligation> obligations,
            Map<Long, CollectionCampaign> campaignMap,
            List<PaymentResponse> payments,
            LocalDate today
    ) {
        Map<Long, BigDecimal> confirmedByObligation = confirmedAmountByObligation(payments);

        BigDecimal totalDue = BigDecimal.ZERO;
        BigDecimal totalCollected = BigDecimal.ZERO;
        long paidCount = 0;
        long unpaidCount = 0;
        long overdueCount = 0;
        long cancelledCount = 0;

        for (FeeObligation ob : obligations) {
            CollectionCampaign camp = campaignMap.get(ob.getCampaignId());
            FeeObligation.PaymentStatus eff = effectiveStatus(ob, camp, today);
            if (eff == FeeObligation.PaymentStatus.CANCELLED) {
                cancelledCount++;
                continue;
            }
            if (ob.getAmountDue() != null) {
                totalDue = totalDue.add(ob.getAmountDue());
            }
            if (ob.getId() != null) {
                totalCollected = totalCollected.add(confirmedByObligation.getOrDefault(ob.getId(), BigDecimal.ZERO));
            }
            if (eff == FeeObligation.PaymentStatus.PAID) {
                paidCount++;
            } else if (eff == FeeObligation.PaymentStatus.OVERDUE) {
                overdueCount++;
            } else {
                unpaidCount++;
            }
        }

        BigDecimal outstanding = totalDue.subtract(totalCollected);
        return new DashboardKpiSummaryDto(
                totalDue,
                totalCollected,
                outstanding,
                calculateRate(totalCollected, totalDue),
                paidCount,
                unpaidCount,
                overdueCount,
                cancelledCount
        );
    }

    private List<PeriodFeeBreakdownDto> buildPeriodBreakdowns(
            List<CollectionCampaign> campaigns,
            List<FeeObligation> obligations,
            List<PaymentResponse> payments
    ) {
        Map<Long, CollectionCampaign> campaignMap = campaigns.stream()
                .filter(c -> c.getStatus() != CollectionCampaign.CampaignStatus.CANCELLED)
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity(), (a, b) -> a));

        Map<String, Long> campaignCountByPeriod = campaignMap.values().stream()
                .filter(c -> c.getCyclePeriod() != null)
                .collect(Collectors.groupingBy(CollectionCampaign::getCyclePeriod, TreeMap::new, Collectors.counting()));

        Map<Long, BigDecimal> confirmedByObligation = confirmedAmountByObligation(payments);
        Map<String, BigDecimal> dueByPeriod = new HashMap<>();
        Map<String, BigDecimal> collectedByPeriod = new HashMap<>();

        for (FeeObligation ob : obligations) {
            CollectionCampaign camp = campaignMap.get(ob.getCampaignId());
            if (camp == null || camp.getCyclePeriod() == null || ob.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED) {
                continue;
            }
            String period = camp.getCyclePeriod();
            dueByPeriod.merge(period, ob.getAmountDue() != null ? ob.getAmountDue() : BigDecimal.ZERO, BigDecimal::add);
            if (ob.getId() != null) {
                collectedByPeriod.merge(period, confirmedByObligation.getOrDefault(ob.getId(), BigDecimal.ZERO), BigDecimal::add);
            }
        }

        return campaignCountByPeriod.entrySet().stream().map(entry -> {
            String period = entry.getKey();
            BigDecimal due = dueByPeriod.getOrDefault(period, BigDecimal.ZERO);
            BigDecimal collected = collectedByPeriod.getOrDefault(period, BigDecimal.ZERO);
            return new PeriodFeeBreakdownDto(
                    period,
                    entry.getValue(),
                    due,
                    collected,
                    due.subtract(collected),
                    calculateRate(collected, due)
            );
        }).toList();
    }

    private List<CampaignFeeBreakdownDto> buildCampaignBreakdowns(
            List<CollectionCampaign> campaigns,
            List<FeeObligation> obligations,
            List<PaymentResponse> payments,
            Map<Long, String> feeTypeNames,
            LocalDate today
    ) {
        Map<Long, List<FeeObligation>> obligationsByCampaign = obligations.stream()
                .collect(Collectors.groupingBy(FeeObligation::getCampaignId));
        Map<Long, BigDecimal> confirmedByObligation = confirmedAmountByObligation(payments);

        return campaigns.stream()
                .sorted(Comparator.comparing(CollectionCampaign::getCyclePeriod, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(CollectionCampaign::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(camp -> {
                    List<FeeObligation> obs = obligationsByCampaign.getOrDefault(camp.getId(), List.of());
                    BigDecimal due = BigDecimal.ZERO;
                    BigDecimal collected = BigDecimal.ZERO;
                    long paid = 0;
                    long unpaid = 0;
                    long overdue = 0;

                    if (camp.getStatus() != CollectionCampaign.CampaignStatus.CANCELLED) {
                        for (FeeObligation ob : obs) {
                            FeeObligation.PaymentStatus eff = effectiveStatus(ob, camp, today);
                            if (eff == FeeObligation.PaymentStatus.CANCELLED) {
                                continue;
                            }
                            if (ob.getAmountDue() != null) {
                                due = due.add(ob.getAmountDue());
                            }
                            if (ob.getId() != null) {
                                collected = collected.add(confirmedByObligation.getOrDefault(ob.getId(), BigDecimal.ZERO));
                            }
                            if (eff == FeeObligation.PaymentStatus.PAID) {
                                paid++;
                            } else if (eff == FeeObligation.PaymentStatus.OVERDUE) {
                                overdue++;
                            } else {
                                unpaid++;
                            }
                        }
                    }

                    return new CampaignFeeBreakdownDto(
                            camp.getId(),
                            camp.getTitle(),
                            camp.getFeeTypeId(),
                            feeTypeNames.get(camp.getFeeTypeId()),
                            camp.getCyclePeriod(),
                            camp.getDueDate(),
                            camp.getStatus().name(),
                            due,
                            collected,
                            due.subtract(collected),
                            calculateRate(collected, due),
                            paid,
                            unpaid,
                            overdue
                    );
                })
                .toList();
    }

    private List<ApartmentFeeBreakdownDto> buildApartmentBreakdowns(
            List<FeeObligation> obligations,
            Map<Long, CollectionCampaign> campaignMap,
            List<PaymentResponse> payments,
            Map<Long, ApartmentInfo> apartmentMap,
            LocalDate today
    ) {
        Map<Long, BigDecimal> confirmedByObligation = confirmedAmountByObligation(payments);
        Map<Long, List<FeeObligation>> byApartmentId = obligations.stream()
                .filter(o -> o.getApartmentId() != null)
                .collect(Collectors.groupingBy(FeeObligation::getApartmentId));

        return byApartmentId.entrySet().stream()
                .map(entry -> {
                    Long aptId = entry.getKey();
                    BigDecimal due = BigDecimal.ZERO;
                    BigDecimal collected = BigDecimal.ZERO;
                    long paid = 0;
                    long unpaid = 0;
                    long overdue = 0;

                    for (FeeObligation ob : entry.getValue()) {
                        CollectionCampaign camp = campaignMap.get(ob.getCampaignId());
                        FeeObligation.PaymentStatus eff = effectiveStatus(ob, camp, today);
                        if (eff == FeeObligation.PaymentStatus.CANCELLED) {
                            continue;
                        }
                        if (ob.getAmountDue() != null) {
                            due = due.add(ob.getAmountDue());
                        }
                        if (ob.getId() != null) {
                            collected = collected.add(confirmedByObligation.getOrDefault(ob.getId(), BigDecimal.ZERO));
                        }
                        if (eff == FeeObligation.PaymentStatus.PAID) {
                            paid++;
                        } else if (eff == FeeObligation.PaymentStatus.OVERDUE) {
                            overdue++;
                        } else {
                            unpaid++;
                        }
                    }

                    String aptNumber = Optional.ofNullable(apartmentMap.get(aptId))
                            .map(ApartmentInfo::number)
                            .orElseGet(() -> findActiveApartmentNumber(aptId));

                    return new ApartmentFeeBreakdownDto(
                            aptId,
                            aptNumber,
                            due,
                            collected,
                            due.subtract(collected),
                            paid,
                            unpaid,
                            overdue
                    );
                })
                .sorted(Comparator.comparing(ApartmentFeeBreakdownDto::apartmentNumber,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private List<FeeObligationReportItemDto> mapObligationReportItems(
            List<FeeObligation> obligations,
            List<PaymentResponse> payments
    ) {
        if (obligations.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        Map<Long, ApartmentInfo> apartmentMap = loadAllApartmentsMap();
        Set<Long> campaignIds = obligations.stream().map(FeeObligation::getCampaignId).collect(Collectors.toSet());
        Map<Long, CollectionCampaign> campaignMap = collectionCampaignRepository.findAllById(campaignIds).stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity()));
        Map<Long, String> feeTypeNames = loadFeeTypeNames();

        Map<Long, PaymentResponse> confirmedPaymentByObligation = payments.stream()
                .filter(p -> p.getObligationId() != null && isConfirmedPayment(p))
                .collect(Collectors.toMap(PaymentResponse::getObligationId, Function.identity(), (a, b) -> a));

        return obligations.stream()
                .sorted(Comparator.comparing(FeeObligation::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(o -> {
                    CollectionCampaign camp = campaignMap.get(o.getCampaignId());
                    FeeObligation.PaymentStatus eff = effectiveStatus(o, camp, today);
                    PaymentResponse confirmedPayment = confirmedPaymentByObligation.get(o.getId());
                    BigDecimal amountDue = o.getAmountDue() != null ? o.getAmountDue() : BigDecimal.ZERO;
                    BigDecimal paidAmount = (eff == FeeObligation.PaymentStatus.CANCELLED || confirmedPayment == null || confirmedPayment.getAmount() == null)
                            ? BigDecimal.ZERO
                            : confirmedPayment.getAmount();
                    BigDecimal outstandingAmount = (eff == FeeObligation.PaymentStatus.CANCELLED)
                            ? BigDecimal.ZERO
                            : amountDue.subtract(paidAmount);
                    String aptNumber = Optional.ofNullable(apartmentMap.get(o.getApartmentId()))
                            .map(ApartmentInfo::number)
                            .orElseGet(() -> findActiveApartmentNumber(o.getApartmentId()));

                    return new FeeObligationReportItemDto(
                            o.getId(),
                            o.getCampaignId(),
                            camp != null ? camp.getTitle() : null,
                            camp != null ? camp.getFeeTypeId() : null,
                            camp != null ? feeTypeNames.get(camp.getFeeTypeId()) : null,
                            camp != null ? camp.getCyclePeriod() : null,
                            o.getApartmentId(),
                            aptNumber,
                            o.getAreaSnapshot(),
                            o.getUnitPriceSnapshot(),
                            amountDue,
                            paidAmount,
                            outstandingAmount,
                            camp != null ? camp.getDueDate() : null,
                            eff.name(),
                            confirmedPayment != null ? confirmedPayment.getPaidAt() : null,
                            o.getCreatedAt()
                    );
                })
                .toList();
    }

    private List<PaymentReportItemDto> enrichPaymentItems(List<PaymentResponse> rawPayments) {
        if (rawPayments.isEmpty()) {
            return List.of();
        }
        Set<Long> obligationIds = rawPayments.stream()
                .map(PaymentResponse::getObligationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, FeeObligation> obligationMap = obligationIds.isEmpty()
                ? Map.of()
                : feeObligationRepository.findAllById(obligationIds).stream()
                .collect(Collectors.toMap(FeeObligation::getId, Function.identity()));

        Set<Long> campaignIds = obligationMap.values().stream()
                .map(FeeObligation::getCampaignId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, CollectionCampaign> campaignMap = campaignIds.isEmpty()
                ? Map.of()
                : collectionCampaignRepository.findAllById(campaignIds).stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity()));

        Map<Long, String> feeTypeNames = loadFeeTypeNames();
        Map<Long, ApartmentInfo> apartmentMap = loadAllApartmentsMap();

        return rawPayments.stream()
                .sorted(Comparator.comparing(PaymentResponse::getPaidAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(PaymentResponse::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(p -> {
                    FeeObligation ob = p.getObligationId() != null ? obligationMap.get(p.getObligationId()) : null;
                    CollectionCampaign camp = (ob != null && ob.getCampaignId() != null)
                            ? campaignMap.get(ob.getCampaignId())
                            : null;
                    String paymentType = p.getDonationCampaignId() != null ? "DONATION" : "MANDATORY";
                    String campaignTitle = p.getCampaignTitle() != null
                            ? p.getCampaignTitle()
                            : (camp != null ? camp.getTitle() : null);
                    String aptNumber = p.getApartmentNumber() != null
                            ? p.getApartmentNumber()
                            : Optional.ofNullable(apartmentMap.get(p.getApartmentId()))
                            .map(ApartmentInfo::number)
                            .orElseGet(() -> findActiveApartmentNumber(p.getApartmentId()));

                    return new PaymentReportItemDto(
                            p.getId(),
                            paymentType,
                            p.getObligationId(),
                            camp != null ? camp.getId() : null,
                            camp != null ? camp.getFeeTypeId() : null,
                            camp != null ? feeTypeNames.get(camp.getFeeTypeId()) : null,
                            camp != null ? camp.getCyclePeriod() : null,
                            p.getDonationCampaignId(),
                            campaignTitle,
                            p.getApartmentId(),
                            aptNumber,
                            p.getPayerPersonId(),
                            p.getAmount(),
                            p.getPaymentMethod(),
                            p.getPaymentStatus(),
                            p.getPaymentSource(),
                            p.getPaidAt(),
                            p.getRecordedByAccountId(),
                            p.getReversalReason(),
                            p.getReversedByAccountId(),
                            p.getReversedAt()
                    );
                })
                .toList();
    }

    private List<CollectionCampaign> filterCampaigns(
            String feePeriod,
            Long feeTypeId,
            Long campaignId,
            String campaignStatus
    ) {
        String normalizedPeriod = normalizeFeePeriod(feePeriod);
        CollectionCampaign.CampaignStatus statusEnum = parseCampaignStatus(campaignStatus);
        return collectionCampaignRepository.findAll().stream()
                .filter(c -> normalizedPeriod == null || normalizedPeriod.equals(c.getCyclePeriod()))
                .filter(c -> feeTypeId == null || feeTypeId.equals(c.getFeeTypeId()))
                .filter(c -> campaignId == null || campaignId.equals(c.getId()))
                .filter(c -> statusEnum == null || statusEnum == c.getStatus())
                .toList();
    }

    private FeeObligation.PaymentStatus effectiveStatus(
            FeeObligation obligation,
            CollectionCampaign campaign,
            LocalDate today
    ) {
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED
                || (campaign != null && campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED)) {
            return FeeObligation.PaymentStatus.CANCELLED;
        }
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.PAID) {
            return FeeObligation.PaymentStatus.PAID;
        }
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.OVERDUE
                || (campaign != null && campaign.getDueDate() != null && today.isAfter(campaign.getDueDate()))) {
            return FeeObligation.PaymentStatus.OVERDUE;
        }
        return FeeObligation.PaymentStatus.UNPAID;
    }

    private Map<Long, BigDecimal> confirmedAmountByObligation(List<PaymentResponse> payments) {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PaymentResponse p : payments) {
            if (p.getObligationId() != null && isConfirmedPayment(p) && p.getAmount() != null) {
                result.merge(p.getObligationId(), p.getAmount(), BigDecimal::add);
            }
        }
        return result;
    }

    private boolean isConfirmedPayment(PaymentResponse p) {
        return p != null && Payment.PaymentStatus.CONFIRMED.name().equalsIgnoreCase(p.getPaymentStatus());
    }

    private BigDecimal sumPaymentAmounts(List<PaymentResponse> payments) {
        return payments.stream()
                .map(PaymentResponse::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateRate(BigDecimal collected, BigDecimal due) {
        if (due == null || due.compareTo(BigDecimal.ZERO) <= 0 || collected == null) {
            return ZERO_RATE;
        }
        return collected.multiply(HUNDRED).divide(due, 2, RoundingMode.HALF_UP);
    }

    private Map<Long, String> loadFeeTypeNames() {
        return feeTypeRepository.findAll().stream()
                .collect(Collectors.toMap(FeeType::getId, FeeType::getName, (a, b) -> a));
    }

    private Map<Long, ApartmentInfo> loadAllApartmentsMap() {
        Map<Long, ApartmentInfo> map = new HashMap<>();
        int page = 0;
        while (true) {
            PageResponse<ApartmentDto> res = apartmentService.getApartments(null, null, null, page, MAX_PAGE_SIZE);
            if (res == null || res.items() == null || res.items().isEmpty()) {
                break;
            }
            for (ApartmentDto dto : res.items()) {
                if (dto.getApartmentId() != null) {
                    map.put(Long.valueOf(dto.getApartmentId()),
                            new ApartmentInfo(dto.getApartmentNumber(), Boolean.TRUE.equals(dto.getIsActive())));
                }
            }
            page++;
            if (page >= res.totalPages()) {
                break;
            }
        }
        if (map.isEmpty()) {
            for (BillableApartmentSnapshot s : safeList(apartmentQueryService.findAllActiveApartments())) {
                if (s.getApartmentId() != null) {
                    map.put(Long.valueOf(s.getApartmentId()), new ApartmentInfo(s.getApartmentNumber(), true));
                }
            }
        }
        return map;
    }

    private String findActiveApartmentNumber(Long apartmentId) {
        if (apartmentId == null) {
            return null;
        }
        return safeList(apartmentQueryService.findAllActiveApartments()).stream()
                .filter(s -> String.valueOf(apartmentId).equals(s.getApartmentId()))
                .map(BillableApartmentSnapshot::getApartmentNumber)
                .findFirst()
                .orElse(null);
    }

    private boolean matchesObligationKeyword(FeeObligationReportItemDto item, String kw) {
        return (item.apartmentNumber() != null && item.apartmentNumber().toLowerCase(Locale.ROOT).contains(kw))
                || (item.campaignTitle() != null && item.campaignTitle().toLowerCase(Locale.ROOT).contains(kw))
                || (item.feeTypeName() != null && item.feeTypeName().toLowerCase(Locale.ROOT).contains(kw));
    }

    private <T> PageResponse<T> paginate(List<T> items, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int totalCount = items.size();
        int totalPages = totalCount == 0 ? 0 : (int) Math.ceil((double) totalCount / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalCount);
        int toIndex = Math.min(fromIndex + safeSize, totalCount);
        List<T> slice = List.copyOf(items.subList(fromIndex, toIndex));
        return new PageResponse<>(slice, safePage, safeSize, totalCount, totalPages);
    }

    private <T> PageResponse<T> emptyPage(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return new PageResponse<>(List.of(), safePage, safeSize, 0, 0);
    }

    private <T> List<T> safeList(List<T> list) {
        return list != null ? list : List.of();
    }

    // ==================== Validation tham số bộ lọc ====================

    private String normalizeFeePeriod(String feePeriod) {
        if (feePeriod == null || feePeriod.isBlank()) {
            return null;
        }
        String trimmed = feePeriod.trim();
        try {
            YearMonth.parse(trimmed);
            return trimmed;
        } catch (DateTimeParseException ex) {
            throw new AppException("INVALID_FEE_PERIOD",
                    "Kỳ thu phải có định dạng YYYY-MM (ví dụ: 2026-11)", HttpStatus.BAD_REQUEST);
        }
    }

    private CollectionCampaign.CampaignStatus parseCampaignStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return CollectionCampaign.CampaignStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_CAMPAIGN_STATUS",
                    "Trạng thái đợt thu không hợp lệ (DRAFT, ACTIVE, CLOSED, CANCELLED)", HttpStatus.BAD_REQUEST);
        }
    }

    private DonationCampaign.DonationStatus parseDonationStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return DonationCampaign.DonationStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_DONATION_STATUS",
                    "Trạng thái đợt đóng góp không hợp lệ (DRAFT, ACTIVE, CLOSED, CANCELLED)", HttpStatus.BAD_REQUEST);
        }
    }

    private FeeObligation.PaymentStatus parseObligationStatus(String paymentStatus) {
        if (paymentStatus == null || paymentStatus.isBlank()) {
            return null;
        }
        try {
            return FeeObligation.PaymentStatus.valueOf(paymentStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_PAYMENT_STATUS",
                    "Trạng thái nghĩa vụ không hợp lệ (UNPAID, PAID, OVERDUE, CANCELLED)", HttpStatus.BAD_REQUEST);
        }
    }

    private Payment.PaymentStatus parsePaymentRecordStatus(String paymentStatus) {
        if (paymentStatus == null || paymentStatus.isBlank()) {
            return null;
        }
        try {
            return Payment.PaymentStatus.valueOf(paymentStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_PAYMENT_STATUS",
                    "Trạng thái thanh toán không hợp lệ (CONFIRMED, REVERSED)", HttpStatus.BAD_REQUEST);
        }
    }

    private Payment.PaymentMethod parsePaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            return null;
        }
        try {
            return Payment.PaymentMethod.valueOf(method.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_PAYMENT_METHOD",
                    "Phương thức thanh toán không hợp lệ (CASH, BANK_TRANSFER, QR)", HttpStatus.BAD_REQUEST);
        }
    }

    private String parsePaymentType(String paymentType) {
        if (paymentType == null || paymentType.isBlank()) {
            return null;
        }
        String normalized = paymentType.trim().toUpperCase(Locale.ROOT);
        if (!"MANDATORY".equals(normalized) && !"DONATION".equals(normalized)) {
            throw new AppException("INVALID_PAYMENT_TYPE",
                    "Loại giao dịch không hợp lệ (MANDATORY, DONATION)", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private DateRange parseDateRange(String fromDateStr, String toDateStr) {
        LocalDate from = parseDate(fromDateStr, "fromDate");
        LocalDate to = parseDate(toDateStr, "toDate");
        if (from != null && to != null && from.isAfter(to)) {
            throw new AppException("INVALID_DATE_RANGE",
                    "Ngày bắt đầu không được lớn hơn ngày kết thúc", HttpStatus.BAD_REQUEST);
        }
        return new DateRange(from, to);
    }

    private LocalDate parseDate(String dateStr, String fieldName) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(dateStr.trim());
        } catch (DateTimeParseException ex) {
            throw new AppException("INVALID_DATE",
                    "Tham số " + fieldName + " phải có định dạng YYYY-MM-DD", HttpStatus.BAD_REQUEST);
        }
    }

    private record ApartmentInfo(String number, boolean active) {}

    private record DateRange(LocalDate from, LocalDate to) {
        boolean contains(LocalDateTime dateTime) {
            if (from == null && to == null) {
                return true;
            }
            if (dateTime == null) {
                return false;
            }
            LocalDate date = dateTime.toLocalDate();
            if (from != null && date.isBefore(from)) {
                return false;
            }
            return to == null || !date.isAfter(to);
        }
    }
}
