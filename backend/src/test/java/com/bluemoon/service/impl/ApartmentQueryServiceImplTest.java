package com.bluemoon.service.impl;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.Household;
import com.bluemoon.entity.HouseholdApartment;
import com.bluemoon.entity.HouseholdPerson;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApartmentQueryServiceImplTest {

    @Mock ApartmentRepository apartmentRepository;
    @Mock AccountRepository accountRepository;
    @Mock HouseholdPersonRepository householdPersonRepository;
    @Mock HouseholdApartmentRepository householdApartmentRepository;
    @InjectMocks ApartmentQueryServiceImpl service;

    @Test
    void activeApartmentsAreSortedByNumber() {
        when(apartmentRepository.findByIsActiveTrue()).thenReturn(List.of(
                new Apartment("B-1", BigDecimal.TEN), new Apartment("A-1", BigDecimal.ONE)));

        assertEquals(List.of("A-1", "B-1"),
                service.findAllActiveApartments().stream().map(s -> s.getApartmentNumber()).toList());
    }

    @Test
    void inactiveApartmentIsRejected() {
        Apartment apartment = new Apartment("A-1", BigDecimal.TEN);
        apartment.setIsActive(false);
        when(apartmentRepository.findById(5L)).thenReturn(Optional.of(apartment));

        assertEquals("APARTMENT_NOT_ACTIVE",
                assertThrows(AppException.class, () -> service.getActiveApartment("5")).getErrorCode());
    }

    @Test
    void nonNumericIdIsNotFound() {
        assertEquals("APARTMENT_NOT_FOUND",
                assertThrows(AppException.class, () -> service.getActiveApartment("abc")).getErrorCode());
    }

    private void accountOfPerson() {
        Person person = new Person("Nguyễn A", null, null, null);
        person.setPersonId(20L);
        Account account = new Account();
        account.setPerson(person);
        when(accountRepository.findById(2L)).thenReturn(Optional.of(account));
    }

    @Test
    void resolvesCurrentApartmentThroughActiveHousehold() {
        accountOfPerson();
        Household household = new Household("Hộ A", null);
        household.setHouseholdId(7L);
        HouseholdPerson membership = new HouseholdPerson();
        membership.setHousehold(household);
        Apartment apartment = new Apartment("A-1", BigDecimal.TEN);
        apartment.setApartmentId(5L);
        HouseholdApartment assignment = new HouseholdApartment();
        assignment.setApartment(apartment);
        assignment.setHousehold(household);
        when(householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(20L))
                .thenReturn(Optional.of(membership));
        when(householdApartmentRepository.findActiveByHouseholdId(7L)).thenReturn(Optional.of(assignment));

        assertEquals(5L, service.getCurrentApartmentForAccount(2L).getApartmentId());
    }

    @Test
    void apartmentIsNullWhenPersonHasNoHousehold() {
        accountOfPerson();
        when(householdPersonRepository.findByPerson_PersonIdAndEndDateIsNull(20L)).thenReturn(Optional.empty());

        var scope = service.getCurrentApartmentForAccount(2L);

        assertEquals(20L, scope.getPersonId());
        assertNull(scope.getApartmentId());
    }
}
