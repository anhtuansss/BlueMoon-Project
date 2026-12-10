package com.bluemoon.service.impl;

import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.Apartment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.service.ApartmentQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Hợp đồng nội bộ F03 cung cấp cho F05, F06, F07 (API_CONTRACT.md mục 4.1).
 */
@Service
public class ApartmentQueryServiceImpl implements ApartmentQueryService {

    private final ApartmentRepository apartmentRepository;
    private final AccountRepository accountRepository;
    private final HouseholdPersonRepository householdPersonRepository;
    private final HouseholdApartmentRepository householdApartmentRepository;

    public ApartmentQueryServiceImpl(ApartmentRepository apartmentRepository,
                                     AccountRepository accountRepository,
                                     HouseholdPersonRepository householdPersonRepository,
                                     HouseholdApartmentRepository householdApartmentRepository) {
        this.apartmentRepository = apartmentRepository;
        this.accountRepository = accountRepository;
        this.householdPersonRepository = householdPersonRepository;
        this.householdApartmentRepository = householdApartmentRepository;
    }

    /** Mọi căn hộ đang hoạt động, kể cả căn trống, sắp theo mã căn hộ. */
    @Override
    @Transactional(readOnly = true)
    public List<BillableApartmentSnapshot> findAllActiveApartments() {
        return apartmentRepository.findByIsActiveTrue().stream()
                .sorted(Comparator.comparing(Apartment::getApartmentNumber))
                .map(this::toSnapshot)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BillableApartmentSnapshot getActiveApartment(String apartmentId) {
        Apartment apartment = apartmentRepository.findById(parseId(apartmentId))
                .orElseThrow(this::apartmentNotFound);

        if (!Boolean.TRUE.equals(apartment.getIsActive())) {
            throw new AppException("APARTMENT_NOT_ACTIVE", "Căn hộ không ở trạng thái hoạt động",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return toSnapshot(apartment);
    }

    /**
     * Căn hộ hiện tại = căn hộ của hộ mà người sở hữu tài khoản đang thuộc (các liên kết chưa có end_date).
     * apartmentId null nếu chưa gắn hộ hoặc hộ chưa gắn căn hộ.
     */
    @Override
    @Transactional(readOnly = true)
    public ResidentApartmentScope getCurrentApartmentForAccount(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản",
                        HttpStatus.NOT_FOUND));

        if (account.getPerson() == null) {
            return new ResidentApartmentScope(accountId, null, null);
        }

        Long personId = account.getPerson().getPersonId();
        Long apartmentId = null;
        Long householdId = null;
        var assignment = householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(personId)
                .flatMap(membership -> householdApartmentRepository
                        .findActiveByHouseholdId(membership.getHousehold().getHouseholdId()));
        if (assignment.isPresent()) {
            apartmentId = assignment.get().getApartment().getApartmentId();
            householdId = assignment.get().getHousehold().getHouseholdId();
        }

        return new ResidentApartmentScope(accountId, personId, apartmentId, householdId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findHouseholdIdForPeriod(Long apartmentId, String feePeriod) {
        YearMonth period;
        try {
            period = YearMonth.parse(feePeriod);
        } catch (DateTimeParseException | NullPointerException e) {
            return Optional.empty();
        }
        LocalDate start = period.atDay(1);
        LocalDate end = period.atEndOfMonth();
        return householdApartmentRepository.findHouseholdIdsInPeriod(apartmentId, start, end).stream().findFirst();
    }

    private BillableApartmentSnapshot toSnapshot(Apartment apartment) {
        return new BillableApartmentSnapshot(
                String.valueOf(apartment.getApartmentId()),
                apartment.getApartmentNumber(),
                apartment.getArea(),
                apartment.getIsActive()
        );
    }

    private Long parseId(String apartmentId) {
        try {
            return Long.valueOf(apartmentId);
        } catch (NumberFormatException e) {
            throw apartmentNotFound();
        }
    }

    private AppException apartmentNotFound() {
        return new AppException("APARTMENT_NOT_FOUND", "Không tìm thấy căn hộ", HttpStatus.NOT_FOUND);
    }
}
