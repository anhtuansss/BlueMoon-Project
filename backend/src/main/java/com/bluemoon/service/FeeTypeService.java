package com.bluemoon.service;

import com.bluemoon.dto.fee.FeeTypeDto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Service quản lý Loại phí bắt buộc (FeeType - Module F05).
 */
public interface FeeTypeService {
    List<FeeTypeDto> getActiveFeeTypes();
    List<FeeTypeDto> getAllFeeTypes();
    FeeTypeDto getFeeTypeById(Long feeTypeId);
    FeeTypeDto updateDefaultUnitPrice(Long feeTypeId, BigDecimal defaultUnitPrice);
}
