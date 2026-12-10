package com.bluemoon.service.impl;

import com.bluemoon.dto.household.ApartmentHouseholdPeriodDto;
import com.bluemoon.dto.request.CreateApartmentRequest;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.HouseholdApartment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.ResidenceChangeRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.ApartmentService;
import com.bluemoon.service.support.ResidenceSupport;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Quản lý căn hộ (F02 - Thành).
 */
@Service
public class ApartmentServiceImpl implements ApartmentService {

    private final ApartmentRepository apartmentRepository;
    private final HouseholdApartmentRepository householdApartmentRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final ResidenceChangeRepository residenceChangeRepository;

    public ApartmentServiceImpl(ApartmentRepository apartmentRepository,
                                HouseholdApartmentRepository householdApartmentRepository,
                                HouseholdPersonRepository householdPersonRepository,
                                ApartmentQueryService apartmentQueryService,
                                ResidenceChangeRepository residenceChangeRepository) {
        this.apartmentRepository = apartmentRepository;
        this.householdApartmentRepository = householdApartmentRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.residenceChangeRepository = residenceChangeRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ApartmentDto> getApartments(UserPrincipal viewer, Boolean isActive, String keyword,
                                                    int page, int size) {
        PageRequest pageRequest = ResidenceSupport.pageRequest(page, size, Sort.by("apartmentNumber"));
        Long onlyApartmentId = null;
        // viewer == null là lời gọi nội bộ (báo cáo F07), không phải request của người dùng
        if (viewer != null && ResidenceSupport.isResident(viewer)) {
            onlyApartmentId = currentApartmentId(viewer);
            if (onlyApartmentId == null) {
                // Không được để null lọt xuống truy vấn vì null nghĩa là "không lọc"
                return PageResponse.from(Page.empty(pageRequest));
            }
        }
        return PageResponse.from(apartmentRepository
                .search(isActive, ResidenceSupport.keywordOrEmpty(keyword), onlyApartmentId, pageRequest)
                .map(ResidenceSupport::toDto));
    }

    @Override
    @Transactional(readOnly = true)
    public ApartmentDto getApartmentById(UserPrincipal viewer, Long id) {
        checkScope(viewer, id);
        return ResidenceSupport.toDto(apartmentRepository.findById(id).orElseThrow(this::notFound));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResidentDto> getCurrentResidents(UserPrincipal viewer, Long apartmentId, int page, int size) {
        checkScope(viewer, apartmentId);
        if (!apartmentRepository.existsById(apartmentId)) {
            throw notFound();
        }
        PageRequest pageRequest = ResidenceSupport.pageRequest(page, size, Sort.by("householdPersonId"));
        Optional<HouseholdApartment> assignment = householdApartmentRepository.findActiveByApartmentId(apartmentId);
        if (assignment.isEmpty()) {
            return PageResponse.from(Page.empty(pageRequest));
        }
        Long householdId = assignment.get().getHousehold().getHouseholdId();
        return PageResponse.from(householdPersonRepository
                .findByHousehold_HouseholdIdAndEndDateIsNull(householdId, pageRequest)
                .map(member -> ResidenceSupport.toDto(member.getPerson())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApartmentHouseholdPeriodDto> getHouseholdHistory(Long apartmentId) {
        if (!apartmentRepository.existsById(apartmentId)) {
            throw notFound();
        }
        return householdApartmentRepository
                .findByApartment_ApartmentIdOrderByStartDateDescAssignmentIdDesc(apartmentId).stream()
                .map(period -> new ApartmentHouseholdPeriodDto(
                        String.valueOf(period.getHousehold().getHouseholdId()),
                        period.getHousehold().getHouseholdName(), period.getStartDate(), period.getEndDate()))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ApartmentDto createApartment(CreateApartmentRequest request) {
        String number = request.getApartmentNumber().trim();
        if (apartmentRepository.existsByApartmentNumber(number)) {
            throw duplicateNumber();
        }
        try {
            return ResidenceSupport.toDto(
                    apartmentRepository.saveAndFlush(new Apartment(number, request.getArea())));
        } catch (DataIntegrityViolationException e) {
            // Hai yêu cầu cùng mã chạy đồng thời: ràng buộc UNIQUE của CSDL chặn yêu cầu sau
            throw duplicateNumber();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ApartmentDto updateApartment(Long id, CreateApartmentRequest request) {
        Apartment apartment = apartmentRepository.findById(id).orElseThrow(this::notFound);
        String number = request.getApartmentNumber().trim();

        // CSDL so sánh không phân biệt hoa thường nên đổi kiểu chữ của chính mã này không phải là trùng
        if (!apartment.getApartmentNumber().equalsIgnoreCase(number)
                && apartmentRepository.existsByApartmentNumber(number)) {
            throw duplicateNumber();
        }

        apartment.setApartmentNumber(number);
        // Đổi diện tích không ảnh hưởng nghĩa vụ phí đã lập vì F05 lưu snapshot
        apartment.setArea(request.getArea());
        try {
            apartmentRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw duplicateNumber();
        }
        return ResidenceSupport.toDto(apartment);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deactivateApartment(Long id) {
        // Không xóa vật lý căn hộ, chỉ chuyển is_active = false
        Apartment apartment = apartmentRepository.findByIdForUpdate(id).orElseThrow(this::notFound);
        if (householdApartmentRepository.findActiveByApartmentId(id).isPresent()) {
            throw new AppException("APARTMENT_HAS_ACTIVE_HOUSEHOLD",
                    "Căn hộ đang có hộ gia đình cư trú, cần kết thúc cư trú trước khi ngừng sử dụng",
                    HttpStatus.CONFLICT);
        }
        if (residenceChangeRepository.existsTemporaryResident(id, LocalDate.now())) {
            throw new AppException("APARTMENT_HAS_TEMPORARY_RESIDENT",
                    "Căn hộ đang có người tạm trú, chỉ ngừng sử dụng được khi đợt tạm trú đã kết thúc",
                    HttpStatus.CONFLICT);
        }
        apartment.setIsActive(false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ApartmentDto activateApartment(Long id) {
        Apartment apartment = apartmentRepository.findByIdForUpdate(id).orElseThrow(this::notFound);
        apartment.setIsActive(true);
        return ResidenceSupport.toDto(apartment);
    }

    private void checkScope(UserPrincipal viewer, Long apartmentId) {
        if (ResidenceSupport.isResident(viewer)
                && !Objects.equals(currentApartmentId(viewer), apartmentId)) {
            throw ResidenceSupport.scopeForbidden();
        }
    }

    private Long currentApartmentId(UserPrincipal viewer) {
        return apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId()).getApartmentId();
    }

    private AppException notFound() {
        return new AppException("APARTMENT_NOT_FOUND", "Không tìm thấy căn hộ", HttpStatus.NOT_FOUND);
    }

    private AppException duplicateNumber() {
        return new AppException("DUPLICATE_APARTMENT_NUMBER", "Số căn hộ đã tồn tại trong hệ thống",
                HttpStatus.CONFLICT);
    }
}
