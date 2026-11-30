package com.bluemoon.service.impl;

import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.MoveOutRequest;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HouseholdServiceImplTest {

    @Mock HouseholdRepository householdRepository;
    @Mock HouseholdApartmentRepository householdApartmentRepository;
    @Mock HouseholdPersonRepository householdPersonRepository;
    @Mock ApartmentRepository apartmentRepository;
    @Mock PersonRepository personRepository;
    @Mock ResidenceChangeRepository residenceChangeRepository;
    @InjectMocks HouseholdServiceImpl service;

    private CreateHouseholdRequest createRequest(LocalDate startDate) {
        CreateHouseholdRequest request = new CreateHouseholdRequest();
        request.setHouseholdName("Hộ A");
        request.setApartmentId(5L);
        request.setStartDate(startDate);
        return request;
    }

    private Apartment existingApartment() {
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        apartment.setApartmentId(5L);
        when(apartmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(apartment));
        return apartment;
    }

    private String createErrorCode(CreateHouseholdRequest request) {
        String code = assertThrows(AppException.class, () -> service.create(request)).getErrorCode();
        verify(householdRepository, never()).save(any());
        return code;
    }

    @Test
    void rejectsInactiveApartment() {
        existingApartment().setIsActive(false);

        assertEquals("APARTMENT_NOT_ACTIVE", createErrorCode(createRequest(null)));
    }

    @Test
    void rejectsOccupiedApartment() {
        existingApartment();
        when(householdApartmentRepository.findActiveByApartmentId(5L))
                .thenReturn(Optional.of(new HouseholdApartment()));

        assertEquals("APARTMENT_ALREADY_OCCUPIED", createErrorCode(createRequest(null)));
    }

    @Test
    void rejectsStartDateOverlappingPreviousHousehold() {
        existingApartment();
        LocalDate start = LocalDate.now().minusDays(10);
        when(householdApartmentRepository.findActiveByApartmentId(5L)).thenReturn(Optional.empty());
        when(householdApartmentRepository.existsOverlapForApartment(5L, start)).thenReturn(true);

        assertEquals("RESIDENCE_PERIOD_OVERLAP", createErrorCode(createRequest(start)));
    }

    @Test
    void rejectsFutureStartDate() {
        assertEquals("INVALID_START_DATE", createErrorCode(createRequest(LocalDate.now().plusDays(1))));
    }

    private void householdAndPerson() {
        Household household = new Household("Hộ A", null);
        household.setHouseholdId(7L);
        Person person = new Person("Nguyễn A", null, null, null);
        person.setPersonId(20L);
        when(householdRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(household));
        activeAssignment(household, LocalDate.now().minusDays(30));
        when(personRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(person));
    }

    @Test
    void personCannotJoinTwoHouseholds() {
        householdAndPerson();
        when(householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(20L))
                .thenReturn(Optional.of(new HouseholdPerson()));

        AppException ex = assertThrows(AppException.class,
                () -> service.addMember(7L, new AddHouseholdMemberRequest(20L, null), 1L));

        assertEquals("PERSON_ALREADY_IN_HOUSEHOLD", ex.getErrorCode());
        verify(householdPersonRepository, never()).saveAndFlush(any());
    }

    @Test
    void memberPeriodsCannotOverlap() {
        householdAndPerson();
        LocalDate start = LocalDate.now().minusDays(3);
        when(householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(20L)).thenReturn(Optional.empty());
        when(householdPersonRepository.existsOverlapForPerson(20L, start)).thenReturn(true);

        AppException ex = assertThrows(AppException.class,
                () -> service.addMember(7L, new AddHouseholdMemberRequest(20L, start), 1L));

        assertEquals("RESIDENCE_PERIOD_OVERLAP", ex.getErrorCode());
        verify(householdPersonRepository, never()).saveAndFlush(any());
    }

    private HouseholdApartment activeAssignment(Household household, LocalDate start) {
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        apartment.setApartmentId(5L);
        HouseholdApartment assignment = new HouseholdApartment();
        assignment.setHousehold(household);
        assignment.setApartment(apartment);
        assignment.setStartDate(start);
        when(householdApartmentRepository.findActiveByHouseholdId(7L)).thenReturn(Optional.of(assignment));
        return assignment;
    }

    private Household lockedHousehold() {
        Household household = new Household("Hộ A", null);
        household.setHouseholdId(7L);
        when(householdRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(household));
        return household;
    }

    private HouseholdPerson member(LocalDate start) {
        Person person = new Person("Nguyễn A", null, null, null);
        person.setPersonId(20L);
        HouseholdPerson member = new HouseholdPerson();
        member.setPerson(person);
        member.setStartDate(start);
        when(householdPersonRepository.findByHousehold_HouseholdIdAndEndDateIsNull(7L)).thenReturn(List.of(member));
        return member;
    }

    @Test
    void moveOutEndsHouseholdMembersAndRecordsHistory() {
        Household household = lockedHousehold();
        HouseholdApartment assignment = activeAssignment(household, LocalDate.now().minusDays(30));
        HouseholdPerson member = member(LocalDate.now().minusDays(20));
        LocalDate end = LocalDate.now().minusDays(1);

        service.moveOut(7L, new MoveOutRequest(end, null), 1L);

        assertFalse(household.getIsActive());
        assertEquals(end, assignment.getEndDate());
        assertEquals(end, member.getEndDate());
        ArgumentCaptor<ResidenceChange> change = ArgumentCaptor.forClass(ResidenceChange.class);
        verify(residenceChangeRepository).save(change.capture());
        assertEquals(ChangeType.MOVE_OUT, change.getValue().getChangeType());
        assertEquals(1L, change.getValue().getRecordedBy());
    }

    @Test
    void moveOutDateCannotPrecedeAMemberStart() {
        Household household = lockedHousehold();
        HouseholdApartment assignment = activeAssignment(household, LocalDate.now().minusDays(30));
        member(LocalDate.now().minusDays(5));

        AppException ex = assertThrows(AppException.class,
                () -> service.moveOut(7L, new MoveOutRequest(LocalDate.now().minusDays(10), null), 1L));

        assertEquals("INVALID_END_DATE", ex.getErrorCode());
        assertNull(assignment.getEndDate());
        assertTrue(household.getIsActive());
        verify(residenceChangeRepository, never()).save(any());
    }

    @Test
    void movedOutHouseholdCannotMoveOutAgain() {
        lockedHousehold().setIsActive(false);

        AppException ex = assertThrows(AppException.class,
                () -> service.moveOut(7L, new MoveOutRequest(null, null), 1L));

        assertEquals("HOUSEHOLD_NOT_ACTIVE", ex.getErrorCode());
    }

    @Test
    void memberCannotJoinBeforeHouseholdMovedIn() {
        activeAssignment(lockedHousehold(), LocalDate.now().minusDays(2));

        AppException ex = assertThrows(AppException.class, () -> service.addMember(7L,
                new AddHouseholdMemberRequest(20L, LocalDate.now().minusDays(3)), 1L));

        assertEquals("INVALID_START_DATE", ex.getErrorCode());
        verify(householdPersonRepository, never()).saveAndFlush(any());
    }
}
