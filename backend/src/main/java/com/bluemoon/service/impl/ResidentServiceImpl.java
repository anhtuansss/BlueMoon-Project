package com.bluemoon.service.impl;

import com.bluemoon.dto.request.CreateResidentRequest;
import com.bluemoon.dto.request.UpdateResidentRequest;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.MyResidenceDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Household;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.ResidentService;
import com.bluemoon.service.support.ResidenceSupport;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Quản lý hồ sơ cư dân (F03 - Thành).
 */
@Service
public class ResidentServiceImpl implements ResidentService {

    private final PersonRepository personRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final ApartmentRepository apartmentRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    public ResidentServiceImpl(PersonRepository personRepository,
                               HouseholdPersonRepository householdPersonRepository,
                               ApartmentRepository apartmentRepository,
                               ApartmentQueryService apartmentQueryService,
                               AccountRepository accountRepository,
                               PasswordEncoder passwordEncoder) {
        this.personRepository = personRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.apartmentRepository = apartmentRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResidentDto> getResidents(String keyword, int page, int size) {
        PageRequest pageRequest = ResidenceSupport.pageRequest(page, size, Sort.by("fullName", "personId"));
        String term = ResidenceSupport.keywordOrEmpty(keyword);
        // Không dùng search("") vì LIKE trên cột NULL sẽ loại hồ sơ thiếu SĐT/CCCD
        return PageResponse.from((term.isEmpty()
                ? personRepository.findAll(pageRequest)
                : personRepository.search(term, pageRequest))
                .map(ResidenceSupport::toDto));
    }

    @Override
    @Transactional(readOnly = true)
    public ResidentDto getResidentById(UserPrincipal viewer, Long id) {
        checkOwnProfile(viewer, id);
        return ResidenceSupport.toDto(personRepository.findById(id).orElseThrow(this::notFound));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResidentDto createResident(CreateResidentRequest request) {
        String identityNumber = ResidenceSupport.blankToNull(request.getIdentityNumber());
        if (identityNumber != null && personRepository.existsByIdentityNumber(identityNumber)) {
            throw duplicateIdentity();
        }

        Person person = new Person(
                request.getFullName().trim(),
                ResidenceSupport.blankToNull(request.getPhone()),
                ResidenceSupport.blankToNull(request.getEmail()),
                identityNumber
        );
        try {
            return ResidenceSupport.toDto(personRepository.saveAndFlush(person));
        } catch (DataIntegrityViolationException e) {
            throw duplicateIdentity();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResidentDto updateResident(UserPrincipal viewer, Long id, UpdateResidentRequest request) {
        checkOwnProfile(viewer, id);
        Person person = personRepository.findById(id).orElseThrow(this::notFound);

        if (ResidenceSupport.isResident(viewer)) {
            // Họ tên và CCCD là thông tin định danh, chỉ BQT/NV được sửa
            checkUnchanged(request.getFullName(), person.getFullName());
            checkUnchanged(request.getIdentityNumber(), person.getIdentityNumber());
        }

        if (request.getFullName() != null) {
            if (request.getFullName().isBlank()) {
                throw new AppException("VALIDATION_FAILED", "Họ và tên không được để trống", HttpStatus.BAD_REQUEST);
            }
            person.setFullName(request.getFullName().trim());
        }
        if (request.getPhone() != null) {
            person.setPhone(ResidenceSupport.blankToNull(request.getPhone()));
        }
        if (request.getEmail() != null) {
            if (ResidenceSupport.isResident(viewer)
                    && !Objects.equals(ResidenceSupport.blankToNull(request.getEmail()), person.getEmail())) {
                requireCurrentPassword(viewer, request.getCurrentPassword());
            }
            person.setEmail(ResidenceSupport.blankToNull(request.getEmail()));
        }
        if (request.getIdentityNumber() != null) {
            String identityNumber = ResidenceSupport.blankToNull(request.getIdentityNumber());
            if (identityNumber != null
                    && !identityNumber.equalsIgnoreCase(person.getIdentityNumber())
                    && personRepository.existsByIdentityNumber(identityNumber)) {
                throw duplicateIdentity();
            }
            person.setIdentityNumber(identityNumber);
        }

        try {
            personRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw duplicateIdentity();
        }
        return ResidenceSupport.toDto(person);
    }

    @Override
    @Transactional(readOnly = true)
    public MyResidenceDto getMyResidence(Long accountId) {
        ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(accountId);
        if (scope.getPersonId() == null) {
            return new MyResidenceDto(String.valueOf(accountId), null, null, null);
        }

        Person person = personRepository.findById(scope.getPersonId()).orElseThrow(this::notFound);

        MyResidenceDto.HouseholdRef household = householdPersonRepository
                .findByPerson_PersonIdAndEndDateIsNull(scope.getPersonId())
                .map(membership -> {
                    Household current = membership.getHousehold();
                    return new MyResidenceDto.HouseholdRef(
                            String.valueOf(current.getHouseholdId()), current.getHouseholdName());
                })
                .orElse(null);

        ApartmentDto apartment = scope.getApartmentId() == null ? null
                : apartmentRepository.findById(scope.getApartmentId()).map(ResidenceSupport::toDto).orElse(null);

        return new MyResidenceDto(String.valueOf(accountId), ResidenceSupport.toDto(person), household, apartment);
    }

    private void checkOwnProfile(UserPrincipal viewer, Long personId) {
        if (ResidenceSupport.isResident(viewer) && !Objects.equals(viewer.getPersonId(), personId)) {
            throw ResidenceSupport.scopeForbidden();
        }
    }

    /** Đổi email của cư dân phải xác nhận bằng mật khẩu hiện tại, tránh chiếm quyền nhận OTP khi phiên bị lộ. */
    private void requireCurrentPassword(UserPrincipal viewer, String currentPassword) {
        boolean ok = currentPassword != null && !currentPassword.isEmpty()
                && accountRepository.findById(viewer.getAccountId())
                        .map(a -> passwordEncoder.matches(currentPassword, a.getPasswordHash()))
                        .orElse(false);
        if (!ok) {
            throw new AppException("CURRENT_PASSWORD_REQUIRED",
                    "Cần nhập đúng mật khẩu hiện tại để đổi email", HttpStatus.FORBIDDEN);
        }
    }

    private void checkUnchanged(String requested, String current) {
        if (requested != null
                && !Objects.equals(ResidenceSupport.blankToNull(requested), current)) {
            throw new AppException("FORBIDDEN", "Cư dân chỉ được cập nhật số điện thoại và email",
                    HttpStatus.FORBIDDEN);
        }
    }

    private AppException notFound() {
        return new AppException("RESIDENT_NOT_FOUND", "Không tìm thấy hồ sơ cư dân", HttpStatus.NOT_FOUND);
    }

    private AppException duplicateIdentity() {
        return new AppException("DUPLICATE_IDENTITY_NUMBER", "Số CMND/CCCD đã tồn tại trên hệ thống",
                HttpStatus.CONFLICT);
    }
}
