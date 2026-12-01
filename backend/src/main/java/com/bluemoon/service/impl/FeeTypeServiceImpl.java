package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeTypeDto;
import com.bluemoon.entity.FeeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.service.FeeTypeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class FeeTypeServiceImpl implements FeeTypeService {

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
    @Transactional
    public FeeTypeDto updateDefaultUnitPrice(Long feeTypeId, BigDecimal defaultUnitPrice) {
        if (defaultUnitPrice == null || defaultUnitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá mặc định phải lớn hơn hoặc bằng 0", HttpStatus.BAD_REQUEST);
        }
        FeeType feeType = feeTypeRepository.findById(feeTypeId)
                .orElseThrow(() -> new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));

        // Cập nhật đơn giá mặc định cho các đợt thu mới; snapshot các đợt thu cũ giữ nguyên
        feeType.setDefaultUnitPrice(defaultUnitPrice.setScale(2, RoundingMode.HALF_UP));
        return toDto(feeTypeRepository.save(feeType));
    }

    private FeeTypeDto toDto(FeeType ft) {
        FeeTypeDto dto = new FeeTypeDto();
        dto.setId(ft.getId());
        dto.setName(ft.getName());
        dto.setUnit(ft.getUnit());
        dto.setDefaultUnitPrice(ft.getDefaultUnitPrice());
        dto.setIsActive(ft.getIsActive());
        dto.setDescription(ft.getDescription());
        return dto;
    }
}
