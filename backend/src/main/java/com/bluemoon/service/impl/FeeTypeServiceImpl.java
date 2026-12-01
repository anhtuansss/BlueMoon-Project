package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeTypeDto;
import com.bluemoon.entity.FeeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.service.FeeTypeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class FeeTypeServiceImpl implements FeeTypeService {

    private static final Logger log = LoggerFactory.getLogger(FeeTypeServiceImpl.class);
    private static final BigDecimal MAX_UNIT_PRICE = new BigDecimal("999999999999.99");

    private final FeeTypeRepository feeTypeRepository;

    public FeeTypeServiceImpl(FeeTypeRepository feeTypeRepository) {
        this.feeTypeRepository = feeTypeRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeTypeDto> getActiveFeeTypes() {
        return feeTypeRepository.findByIsActiveTrueOrderByIdAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeTypeDto> getAllFeeTypes() {
        return feeTypeRepository.findAllByOrderByIdAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FeeTypeDto getFeeTypeById(Long feeTypeId) {
        FeeType feeType = feeTypeRepository.findById(feeTypeId)
                .orElseThrow(() -> new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));
        return toDto(feeType);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeTypeDto updateDefaultUnitPrice(Long feeTypeId, BigDecimal defaultUnitPrice) {
        if (defaultUnitPrice == null || defaultUnitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá mặc định phải lớn hơn hoặc bằng 0", HttpStatus.BAD_REQUEST);
        }
        BigDecimal normalizedPrice = defaultUnitPrice.setScale(2, RoundingMode.HALF_UP);
        if (normalizedPrice.compareTo(MAX_UNIT_PRICE) > 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá vượt quá giới hạn tối đa cho phép", HttpStatus.BAD_REQUEST);
        }

        FeeType feeType = feeTypeRepository.findById(feeTypeId)
                .orElseThrow(() -> new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));

        BigDecimal previousPrice = feeType.getDefaultUnitPrice();
        // Chỉ cập nhật đơn giá mặc định cho các đợt thu mới; snapshot các đợt thu cũ giữ nguyên bất biến
        feeType.setDefaultUnitPrice(normalizedPrice);
        FeeType saved = feeTypeRepository.save(feeType);

        log.info("Đã cập nhật đơn giá mặc định cho loại phí id={} ('{}') từ {} thành {}",
                saved.getId(), saved.getName(), previousPrice, normalizedPrice);
        return toDto(saved);
    }

    private FeeTypeDto toDto(FeeType ft) {
        FeeTypeDto dto = new FeeTypeDto();
        dto.setId(ft.getId());
        dto.setName(ft.getName());
        dto.setUnit(ft.getUnit());
        dto.setDefaultUnitPrice(ft.getDefaultUnitPrice());
        dto.setIsActive(ft.getIsActive());
        dto.setDescription(ft.getDescription());
        dto.setCreatedAt(ft.getCreatedAt());
        return dto;
    }
}
