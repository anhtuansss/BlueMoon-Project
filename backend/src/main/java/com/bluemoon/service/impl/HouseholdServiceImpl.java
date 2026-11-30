package com.bluemoon.service.impl;

import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.household.HouseholdHistoryDto;
import com.bluemoon.dto.household.MoveOutRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.Household;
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
import com.bluemoon.service.HouseholdService;
import com.bluemoon.service.support.ResidenceSupport;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Quản lý hộ gia đình và thành viên (F03), chuyển đến/chuyển đi (F04) - Thành.
 * Thao tác ghi khóa theo thứ tự hộ -> cư dân và dùng READ_COMMITTED để đọc dữ liệu mới sau khi chờ khóa.
 */
@Service
public class HouseholdServiceImpl implements HouseholdService {

    private final HouseholdRepository householdRepository;
    private final HouseholdApartmentRepository householdApartmentRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final ApartmentRepository apartmentRepository;
    private final PersonRepository personRepository;
    private final ResidenceChangeRepository residenceChangeRepository;

    public HouseholdServiceImpl(HouseholdRepository householdRepository,
                                HouseholdApartmentRepository householdApartmentRepository,
                                HouseholdPersonRepository householdPersonRepository,
                                ApartmentRepository apartmentRepository,
                                PersonRepository personRepository,
                                ResidenceChangeRepository residenceChangeRepository) {
        this.householdRepository = householdRepository;
        this.householdApartmentRepository = householdApartmentRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.apartmentRepository = apartmentRepository;
        this.personRepository = personRepository;
        this.residenceChangeRepository = residenceChangeRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HouseholdDto> findAll(String keyword, int page, int size) {
        PageRequest pageRequest = ResidenceSupport.pageRequest(page, size, Sort.by("householdName", "householdId"));
        String term = ResidenceSupport.keywordOrEmpty(keyword);
        return PageResponse.from((term.isEmpty()
                ? householdRepository.findAll(pageRequest)
                : householdRepository.search(term, pageRequest))
                .map(this::mapToDto));
    }

    @Override
    @Transactional(readOnly = true)
    public HouseholdDto findById(Long id) {
        return mapToDto(householdRepository.findById(id).orElseThrow(this::householdNotFound));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HouseholdDto create(CreateHouseholdRequest request) {
        LocalDate startDate = ResidenceSupport.resolveStartDate(request.getStartDate());
        Apartment apartment = apartmentRepository.findByIdForUpdate(request.getApartmentId())
                .orElseThrow(() -> new AppException("APARTMENT_NOT_FOUND", "Không tìm thấy căn hộ",
                        HttpStatus.NOT_FOUND));

        if (!Boolean.TRUE.equals(apartment.getIsActive())) {
            throw new AppException("APARTMENT_NOT_ACTIVE", "Căn hộ không ở trạng thái hoạt động",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (householdApartmentRepository.findActiveByApartmentId(apartment.getApartmentId()).isPresent()) {
            throw apartmentOccupied();
        }
        if (householdApartmentRepository.existsOverlapForApartment(apartment.getApartmentId(), startDate)) {
            throw new AppException("RESIDENCE_PERIOD_OVERLAP",
                    "Ngày bắt đầu trùng với thời gian cư trú của hộ trước tại căn hộ này", HttpStatus.CONFLICT);
        }

        Household household = householdRepository.save(new Household(
                request.getHouseholdName().trim(),
                ResidenceSupport.blankToNull(request.getContactPhone())));

        HouseholdApartment assignment = new HouseholdApartment();
        assignment.setHousehold(household);
        assignment.setApartment(apartment);
        assignment.setStartDate(startDate);
        try {
            householdApartmentRepository.saveAndFlush(assignment);
        } catch (DataIntegrityViolationException e) {
            throw apartmentOccupied();
        }

        return mapToDto(household);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public HouseholdDto addMember(Long householdId, AddHouseholdMemberRequest request, Long recordedBy) {
        LocalDate startDate = ResidenceSupport.resolveStartDate(request.getStartDate());
        Household household = lockActiveHousehold(householdId);
        HouseholdApartment assignment = householdApartmentRepository.findActiveByHouseholdId(householdId)
                .orElseThrow(this::householdWithoutApartment);
        if (startDate.isBefore(assignment.getStartDate())) {
            throw new AppException("INVALID_START_DATE",
                    "Ngày bắt đầu không được trước ngày hộ vào ở căn hộ", HttpStatus.BAD_REQUEST);
        }
        // Khóa hồ sơ để hai yêu cầu không cùng gán một người vào hai hộ
        Person person = personRepository.findByIdForUpdate(request.getPersonId())
                .orElseThrow(() -> new AppException("RESIDENT_NOT_FOUND", "Không tìm thấy hồ sơ cư dân",
                        HttpStatus.NOT_FOUND));

        if (householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(person.getPersonId()).isPresent()) {
            throw alreadyInHousehold();
        }
        if (householdPersonRepository.existsOverlapForPerson(person.getPersonId(), startDate)
                || householdPersonRepository.existsByHousehold_HouseholdIdAndPerson_PersonIdAndStartDate(
                        householdId, person.getPersonId(), startDate)) {
            throw new AppException("RESIDENCE_PERIOD_OVERLAP",
                    "Ngày bắt đầu trùng với lịch sử cư trú của người này", HttpStatus.CONFLICT);
        }

        HouseholdPerson membership = new HouseholdPerson();
        membership.setHousehold(household);
        membership.setPerson(person);
        membership.setStartDate(startDate);
        try {
            householdPersonRepository.saveAndFlush(membership);
        } catch (DataIntegrityViolationException e) {
            throw alreadyInHousehold();
        }
        record(person, assignment.getApartment(), ChangeType.MOVE_IN, startDate, null, recordedBy);

        return mapToDto(household);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public HouseholdDto moveOut(Long householdId, MoveOutRequest request, Long recordedBy) {
        Household household = lockActiveHousehold(householdId);
        HouseholdApartment assignment = householdApartmentRepository.findActiveByHouseholdId(householdId)
                .orElseThrow(this::householdWithoutApartment);
        List<HouseholdPerson> members =
                householdPersonRepository.findByHousehold_HouseholdIdAndEndDateIsNull(householdId);

        // Ngày chuyển đi không được trước ngày vào ở của hộ hay của bất kỳ thành viên nào
        LocalDate latestStart = members.stream()
                .map(HouseholdPerson::getStartDate)
                .reduce(assignment.getStartDate(), (x, y) -> x.isAfter(y) ? x : y);
        LocalDate endDate = ResidenceSupport.resolveEndDate(request.effectiveDate(), latestStart);

        members.forEach(member ->
                endMembership(member, assignment.getApartment(), endDate, request.notes(), recordedBy));
        assignment.setEndDate(endDate);
        household.setIsActive(false);
        householdApartmentRepository.flush();

        return mapToDto(household);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public HouseholdDto removeMember(Long householdId, Long personId, MoveOutRequest request, Long recordedBy) {
        Household household = householdRepository.findByIdForUpdate(householdId)
                .orElseThrow(this::householdNotFound);
        HouseholdPerson member = householdPersonRepository
                .findByHousehold_HouseholdIdAndPerson_PersonIdAndEndDateIsNull(householdId, personId)
                .orElseThrow(() -> new AppException("MEMBER_NOT_IN_HOUSEHOLD",
                        "Cư dân không phải thành viên hiện tại của hộ", HttpStatus.NOT_FOUND));
        LocalDate endDate = ResidenceSupport.resolveEndDate(request.effectiveDate(), member.getStartDate());

        // Hộ không gắn căn hộ nào thì chỉ kết thúc quan hệ, vì ResidenceChange bắt buộc có căn hộ
        Apartment apartment = householdApartmentRepository.findActiveByHouseholdId(householdId)
                .map(HouseholdApartment::getApartment)
                .orElse(null);
        endMembership(member, apartment, endDate, request.notes(), recordedBy);
        householdPersonRepository.flush();

        return mapToDto(household);
    }

    @Override
    @Transactional(readOnly = true)
    public HouseholdHistoryDto history(Long householdId) {
        if (!householdRepository.existsById(householdId)) {
            throw householdNotFound();
        }
        return new HouseholdHistoryDto(
                householdApartmentRepository
                        .findByHousehold_HouseholdIdOrderByStartDateDescAssignmentIdDesc(householdId).stream()
                        .map(ha -> new HouseholdHistoryDto.ApartmentPeriod(
                                String.valueOf(ha.getApartment().getApartmentId()),
                                ha.getApartment().getApartmentNumber(), ha.getStartDate(), ha.getEndDate()))
                        .toList(),
                householdPersonRepository
                        .findByHousehold_HouseholdIdOrderByStartDateDescHouseholdPersonIdDesc(householdId).stream()
                        .map(hp -> new HouseholdHistoryDto.MemberPeriod(
                                String.valueOf(hp.getPerson().getPersonId()),
                                hp.getPerson().getFullName(), hp.getStartDate(), hp.getEndDate()))
                        .toList());
    }

    private Household lockActiveHousehold(Long householdId) {
        Household household = householdRepository.findByIdForUpdate(householdId)
                .orElseThrow(this::householdNotFound);
        if (!Boolean.TRUE.equals(household.getIsActive())) {
            throw new AppException("HOUSEHOLD_NOT_ACTIVE", "Hộ gia đình không còn hoạt động",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return household;
    }

    /** Kết thúc quan hệ thành viên, đóng tạm vắng còn mở tại căn hộ và ghi MOVE_OUT. */
    private void endMembership(HouseholdPerson member, Apartment apartment, LocalDate endDate, String notes,
                               Long recordedBy) {
        member.setEndDate(endDate);
        if (apartment == null) {
            return;
        }
        for (ResidenceChange absence : residenceChangeRepository
                .findByPerson_PersonIdAndApartment_ApartmentIdAndChangeType(
                        member.getPerson().getPersonId(), apartment.getApartmentId(), ChangeType.TEMPORARY_ABSENCE)) {
            if (absence.getEffectiveFrom().isAfter(endDate)) {
                throw ResidenceSupport.invalidEndDate(
                        "Ngày chuyển đi trước một đợt tạm vắng đã ghi nhận của " + member.getPerson().getFullName());
            }
            if (absence.getEffectiveTo() == null) {
                absence.setEffectiveTo(endDate);
            }
        }
        record(member.getPerson(), apartment, ChangeType.MOVE_OUT, endDate, notes, recordedBy);
    }

    private void record(Person person, Apartment apartment, ChangeType type, LocalDate date, String notes,
                        Long recordedBy) {
        residenceChangeRepository.save(new ResidenceChange(person, apartment, type, date, null,
                ResidenceSupport.blankToNull(notes), recordedBy));
    }

    private AppException householdWithoutApartment() {
        return new AppException("HOUSEHOLD_HAS_NO_APARTMENT", "Hộ gia đình hiện không ở căn hộ nào",
                HttpStatus.UNPROCESSABLE_ENTITY);
    }

    private HouseholdDto mapToDto(Household household) {
        HouseholdDto dto = new HouseholdDto();
        dto.setHouseholdId(String.valueOf(household.getHouseholdId()));
        dto.setHouseholdName(household.getHouseholdName());
        dto.setContactPhone(household.getContactPhone());
        dto.setIsActive(household.getIsActive());
        dto.setCreatedAt(household.getCreatedAt());

        householdApartmentRepository.findActiveByHouseholdId(household.getHouseholdId())
                .ifPresent(assignment -> {
                    Apartment apartment = assignment.getApartment();
                    dto.setApartmentId(String.valueOf(apartment.getApartmentId()));
                    dto.setApartmentNumber(apartment.getApartmentNumber());
                });

        dto.setMemberCount(Math.toIntExact(
                householdPersonRepository.countByHousehold_HouseholdIdAndEndDateIsNull(household.getHouseholdId())));

        return dto;
    }

    private AppException householdNotFound() {
        return new AppException("HOUSEHOLD_NOT_FOUND", "Không tìm thấy hộ gia đình", HttpStatus.NOT_FOUND);
    }

    private AppException apartmentOccupied() {
        return new AppException("APARTMENT_ALREADY_OCCUPIED", "Căn hộ đang có hộ gia đình khác cư trú",
                HttpStatus.CONFLICT);
    }

    private AppException alreadyInHousehold() {
        return new AppException("PERSON_ALREADY_IN_HOUSEHOLD", "Cư dân đang thuộc một hộ gia đình",
                HttpStatus.CONFLICT);
    }
}
