package com.bluemoon.service;

import com.bluemoon.dto.fee.AdjustObligationAmountRequest;
import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.fee.FeeObligationHistoryDto;
import com.bluemoon.dto.fee.PayableObligationSnapshot;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

/**
 * Hợp đồng nội bộ & truy vấn nghĩa vụ phí bắt buộc (Module F05 cung cấp cho F06/F07).
 * F06 gọi getPayableObligation(id) trước khi tạo Payment/PaymentRequest.
 */
public interface FeeObligationQueryService {
    PayableObligationSnapshot getPayableObligation(Long obligationId);
    FeeObligationDto getObligationById(UserPrincipal viewer, Long obligationId);
    List<FeeObligationDto> getObligationsForViewer(UserPrincipal viewer, Long campaignId, Long apartmentId);
    PageResponse<FeeObligationDto> getObligationsPageForViewer(UserPrincipal viewer,
                                                               Long campaignId,
                                                               Long apartmentId,
                                                               String paymentStatus,
                                                               int page,
                                                               int size);
    FeeObligationDto adjustAmount(Long obligationId, AdjustObligationAmountRequest request, Long changedByAccountId);
    List<FeeObligationHistoryDto> getHistory(Long obligationId);
    void markObligationAsPaid(Long obligationId, Long paymentId);
    void revertObligationPayment(Long obligationId);
}
