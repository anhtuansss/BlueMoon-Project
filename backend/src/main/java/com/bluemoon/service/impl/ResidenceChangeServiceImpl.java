package com.bluemoon.service.impl;

import com.bluemoon.dto.request.CreateResidenceChangeRequest;
import com.bluemoon.dto.request.EndResidenceChangeRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidenceChangeDto;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.HouseholdApartment;
import com.bluemoon.entity.HouseholdPerson;
import com.bluemoon.entity.Person;
import com.bluemoon.entity.ResidenceChange;
import com.bluemoon.entity.ResidenceChange.ChangeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.HouseholdRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.repository.ResidenceChangeRepository;
import com.bluemoon.service.ResidenceChangeService;
import com.bluemoon.service.support.ResidenceSupport;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Biến động cư trú (F04 - Thành). Tạm trú/tạm vắng chỉ ghi sự kiện, không đổi thành viên hộ.
 * Thứ tự khóa: hộ -> cư dân -> căn hộ.
 */
@Service
public class ResidenceChangeServiceImpl implements ResidenceChangeService {

    private final ResidenceChangeRepository residenceChangeRepository;
    private final HouseholdRepository householdRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final HouseholdApartmentRepository householdApartmentRepository;
    private final PersonRepository personRepository;
    private final ApartmentRepository apartmentRepository;

    public ResidenceChangeServiceImpl(ResidenceChangeRepository residenceChangeRepository,
                                      HouseholdRepository householdRepository,
                                      HouseholdPersonRepository householdPersonRepository,
                                      HouseholdApartmentRepository householdApartmentRepository,
                                      PersonRepository personRepository,
                                      ApartmentRepository apartmentRepository) {
        this.residenceChangeRepository = residenceChangeRepository;
        this.householdRepository = householdRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.householdApartmentRepository = householdApartmentRepository;
        this.personRepository = personRepository;
        this.apartmentRepository = apartmentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResidenceChangeDto> search(String changeType, Long personId, Long apartmentId,
                                                   String keyword, int page, int size) {
        ChangeType type = ResidenceSupport.blankToNull(changeType) == null ? null : parseType(changeType.trim());
        Sort sort = Sort.by(Sort.Direction.DESC, "effectiveFrom", "residenceChangeId");
        return PageResponse.from(residenceChangeRepository
                .search(type, personId, apartmentId, ResidenceSupport.keywordOrEmpty(keyword),
                        ResidenceSupport.pageRequest(page, size, sort))
                .map(this::mapToDto));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public ResidenceChangeDto create(CreateResidenceChangeRequest request, Long recordedBy) {
        ChangeType type = parseType(request.changeType());
        if (!type.isTemporary()) {
            throw new AppException("INVALID_CHANGE_TYPE",
                    "Chuyển đến/chuyển đi được ghi nhận khi thêm hoặc cho thành viên rời hộ",
                    HttpStatus.BAD_REQUEST);
        }
        LocalDate from = request.effectiveFrom();
        LocalDate to = request.effectiveTo();
        if (from.isAfter(LocalDate.now())) {
            throw new AppException("INVALID_START_DATE", "Ngày bắt đầu không được ở tương lai",
                    HttpStatus.BAD_REQUEST);
        }
        // Ngày kết thúc dự kiến được phép ở tương lai
        if (to != null && to.isBefore(from)) {
            throw ResidenceSupport.invalidEndDate("Ngày kết thúc không được trước ngày bắt đầu");
        }

        if (type == ChangeType.TEMPORARY_ABSENCE) {
            // Khóa hộ trước để không ghi tạm vắng trong lúc người này đang chuyển đi
            householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(request.personId())
                    .ifPresent(m -> householdRepository.findByIdForUpdate(m.getHousehold().getHouseholdId()));
        }
        Person person = personRepository.findByIdForUpdate(request.personId())
                .orElseThrow(() -> new AppException("RESIDENT_NOT_FOUND", "Không tìm thấy hồ sơ cư dân",
                        HttpStatus.NOT_FOUND));
        Apartment apartment = apartmentRepository.findByIdForUpdate(request.apartmentId())
                .orElseThrow(() -> new AppException("APARTMENT_NOT_FOUND", "Không tìm thấy căn hộ",
                        HttpStatus.NOT_FOUND));

        Optional<HouseholdPerson> membership =
                householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(person.getPersonId());
        // Liên kết căn hộ hiện tại của người này, chỉ khi đúng là căn hộ đang xét
        Optional<HouseholdApartment> home = membership
                .flatMap(m -> householdApartmentRepository
                        .findActiveByHouseholdId(m.getHousehold().getHouseholdId()))
                .filter(ha -> ha.getApartment().getApartmentId().equals(apartment.getApartmentId()));

        if (type == ChangeType.TEMPORARY_ABSENCE) {
            if (home.isEmpty()) {
                throw new AppException("PERSON_NOT_RESIDING_IN_APARTMENT",
                        "Chỉ ghi nhận tạm vắng cho người đang cư trú tại căn hộ này",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (from.isBefore(membership.orElseThrow().getStartDate())
                    || from.isBefore(home.get().getStartDate())) {
                throw new AppException("INVALID_START_DATE",
                        "Ngày tạm vắng không được trước ngày bắt đầu cư trú", HttpStatus.BAD_REQUEST);
            }
        } else {
            if (!Boolean.TRUE.equals(apartment.getIsActive())) {
                throw new AppException("APARTMENT_NOT_ACTIVE", "Căn hộ không ở trạng thái hoạt động",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (home.isPresent()) {
                throw new AppException("PERSON_ALREADY_RESIDES_IN_APARTMENT",
                        "Người này đang là thành viên của hộ ở căn hộ này", HttpStatus.CONFLICT);
            }
        }
        if (residenceChangeRepository.existsOverlap(person.getPersonId(), type, from, to)) {
            throw new AppException("RESIDENCE_PERIOD_OVERLAP",
                    "Thời gian trùng với một bản ghi cùng loại của người này", HttpStatus.CONFLICT);
        }

        return mapToDto(residenceChangeRepository.save(new ResidenceChange(person, apartment, type, from, to,
                ResidenceSupport.blankToNull(request.notes()), recordedBy)));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public ResidenceChangeDto end(Long residenceChangeId, EndResidenceChangeRequest request) {
        ResidenceChange change = residenceChangeRepository.findByIdForUpdate(residenceChangeId)
                .orElseThrow(() -> new AppException("RESIDENCE_CHANGE_NOT_FOUND",
                        "Không tìm thấy biến động cư trú", HttpStatus.NOT_FOUND));
        if (!change.getChangeType().isTemporary()) {
            throw new AppException("INVALID_CHANGE_TYPE", "Chỉ tạm trú và tạm vắng mới có ngày kết thúc",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        // Ngày kết thúc ở tương lai mới chỉ là dự kiến nên vẫn được kết thúc sớm
        if (change.getEffectiveTo() != null && !change.getEffectiveTo().isAfter(LocalDate.now())) {
            throw new AppException("RESIDENCE_CHANGE_ALREADY_ENDED",
                    "Bản ghi đã kết thúc, không được ghi đè lịch sử", HttpStatus.CONFLICT);
        }
        change.setEffectiveTo(ResidenceSupport.resolveEndDate(request.effectiveTo(), change.getEffectiveFrom()));
        return mapToDto(change);
    }

    private ChangeType parseType(String value) {
        try {
            return ChangeType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new AppException("INVALID_CHANGE_TYPE", "Loại biến động không hợp lệ", HttpStatus.BAD_REQUEST);
        }
    }

    private ResidenceChangeDto mapToDto(ResidenceChange change) {
        return new ResidenceChangeDto(
                String.valueOf(change.getResidenceChangeId()),
                String.valueOf(change.getPerson().getPersonId()),
                change.getPerson().getFullName(),
                String.valueOf(change.getApartment().getApartmentId()),
                change.getApartment().getApartmentNumber(),
                change.getChangeType().name(),
                change.getEffectiveFrom(),
                change.getEffectiveTo(),
                change.getNotes(),
                String.valueOf(change.getRecordedBy()),
                change.getRecordedAt());
    }
}
