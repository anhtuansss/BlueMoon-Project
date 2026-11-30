package com.bluemoon.service.impl;

import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.Household;
import com.bluemoon.entity.HouseholdApartment;
import com.bluemoon.entity.HouseholdPerson;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.HouseholdRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.service.HouseholdService;
import com.bluemoon.service.support.ResidenceSupport;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Quản lý hộ gia đình và thành viên (F03 - Thành).
 */
@Service
public class HouseholdServiceImpl implements HouseholdService {

    private final HouseholdRepository householdRepository;
    private final HouseholdApartmentRepository householdApartmentRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final ApartmentRepository apartmentRepository;
    private final PersonRepository personRepository;

    public HouseholdServiceImpl(HouseholdRepository householdRepository,
                                HouseholdApartmentRepository householdApartmentRepository,
                                HouseholdPersonRepository householdPersonRepository,
                                ApartmentRepository apartmentRepository,
                                PersonRepository personRepository) {
        this.householdRepository = householdRepository;
        this.householdApartmentRepository = householdApartmentRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.apartmentRepository = apartmentRepository;
        this.personRepository = personRepository;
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
    @Transactional(rollbackFor = Exception.class)
    public HouseholdDto addMember(Long householdId, AddHouseholdMemberRequest request) {
        LocalDate startDate = ResidenceSupport.resolveStartDate(request.getStartDate());
        Household household = householdRepository.findById(householdId).orElseThrow(this::householdNotFound);
        if (!Boolean.TRUE.equals(household.getIsActive())) {
            throw new AppException("HOUSEHOLD_NOT_ACTIVE", "Hộ gia đình không còn hoạt động",
                    HttpStatus.UNPROCESSABLE_ENTITY);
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

        return mapToDto(household);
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
