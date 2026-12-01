package com.bluemoon.service.impl;

import com.bluemoon.dto.request.CreateResidenceChangeRequest;
import com.bluemoon.dto.request.EndResidenceChangeRequest;
import com.bluemoon.entity.Apartment;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResidenceChangeServiceImplTest {

    @Mock ResidenceChangeRepository residenceChangeRepository;
    @Mock HouseholdRepository householdRepository;
    @Mock HouseholdPersonRepository householdPersonRepository;
    @Mock HouseholdApartmentRepository householdApartmentRepository;
    @Mock PersonRepository personRepository;
    @Mock ApartmentRepository apartmentRepository;
    @InjectMocks ResidenceChangeServiceImpl service;

    private CreateResidenceChangeRequest request(String type) {
        return new CreateResidenceChangeRequest(20L, 5L, type, LocalDate.now().minusDays(1), null, null);
    }

    private void personAndApartmentWithoutMembership() {
        Person person = new Person("Nguyễn A", null, null, null);
        person.setPersonId(20L);
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        apartment.setApartmentId(5L);
        when(personRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(person));
        when(apartmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(apartment));
        when(householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(20L)).thenReturn(Optional.empty());
    }

    private String createError(String type) {
        String code = assertThrows(AppException.class, () -> service.create(request(type), 1L)).getErrorCode();
        verify(residenceChangeRepository, never()).save(any());
        return code;
    }

    @Test
    void moveEventsCannotBeEnteredDirectly() {
        assertEquals("INVALID_CHANGE_TYPE", createError("MOVE_IN"));
        assertEquals("INVALID_CHANGE_TYPE", createError("MOVE_OUT"));
    }

    @Test
    void absenceRequiresResidency() {
        personAndApartmentWithoutMembership();

        assertEquals("PERSON_NOT_RESIDING_IN_APARTMENT", createError("TEMPORARY_ABSENCE"));
    }

    @Test
    void temporaryPeriodsCannotOverlap() {
        personAndApartmentWithoutMembership();
        when(residenceChangeRepository.existsOverlap(eq(20L), eq(ChangeType.TEMPORARY_RESIDENCE), any(), isNull()))
                .thenReturn(true);

        assertEquals("RESIDENCE_PERIOD_OVERLAP", createError("TEMPORARY_RESIDENCE"));
    }

    @Test
    void recordedEndDateIsNeverOverwritten() {
        LocalDate end = LocalDate.now().minusDays(1);
        ResidenceChange change = new ResidenceChange(null, null, ChangeType.TEMPORARY_RESIDENCE,
                end.minusDays(5), end, null, 1L);
        when(residenceChangeRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(change));

        AppException ex = assertThrows(AppException.class,
                () -> service.end(9L, new EndResidenceChangeRequest(LocalDate.now())));

        assertEquals("RESIDENCE_CHANGE_ALREADY_ENDED", ex.getErrorCode());
        assertEquals(end, change.getEffectiveTo());
    }
}
