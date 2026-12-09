package com.bluemoon.service.impl;

import com.bluemoon.dto.request.CreateApartmentRequest;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.Apartment;
import com.bluemoon.entity.HouseholdApartment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.ResidenceChangeRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApartmentServiceImplTest {

    @Mock ApartmentRepository apartmentRepository;
    @Mock HouseholdApartmentRepository householdApartmentRepository;
    @Mock HouseholdPersonRepository householdPersonRepository;
    @Mock ApartmentQueryService apartmentQueryService;
    @Mock ResidenceChangeRepository residenceChangeRepository;
    @InjectMocks ApartmentServiceImpl service;

    private final UserPrincipal staff = new UserPrincipal(1L, 1L, "nv", "", "NV");
    private final UserPrincipal resident = new UserPrincipal(2L, 20L, "cudan", "", "RESIDENT");

    private void residentLivesIn(Long apartmentId) {
        when(apartmentQueryService.getCurrentApartmentForAccount(2L))
                .thenReturn(new ResidentApartmentScope(2L, 20L, apartmentId));
    }

    @Test
    void residentCannotReadAnotherApartment() {
        residentLivesIn(5L);

        AppException ex = assertThrows(AppException.class, () -> service.getApartmentById(resident, 6L));

        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN", ex.getErrorCode());
        verifyNoInteractions(apartmentRepository);
    }

    @Test
    void residentCannotListResidentsOfAnotherApartment() {
        residentLivesIn(null);

        AppException ex = assertThrows(AppException.class,
                () -> service.getCurrentResidents(resident, 6L, 0, 20));

        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void residentListIsRestrictedToOwnApartment() {
        residentLivesIn(5L);
        when(apartmentRepository.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.getApartments(resident, null, null, 0, 20);

        verify(apartmentRepository).search(isNull(), eq(""), eq(5L), any());
    }

    @Test
    void residentWithoutApartmentGetsEmptyListInsteadOfEverything() {
        residentLivesIn(null);

        assertTrue(service.getApartments(resident, null, null, 0, 20).items().isEmpty());
        verifyNoInteractions(apartmentRepository);
    }

    @Test
    void pageSizeIsClamped() {
        when(apartmentRepository.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        service.getApartments(staff, true, "  A-1 ", -3, 5000);

        verify(apartmentRepository).search(eq(true), eq("A-1"), isNull(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
    }

    @Test
    void internalCallWithoutViewerListsEveryApartment() {
        when(apartmentRepository.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.getApartments(null, null, null, 0, 100);

        verify(apartmentRepository).search(isNull(), eq(""), isNull(), any(Pageable.class));
    }

    @Test
    void duplicateApartmentNumberIsRejected() {
        when(apartmentRepository.existsByApartmentNumber("A-101")).thenReturn(true);

        AppException ex = assertThrows(AppException.class,
                () -> service.createApartment(new CreateApartmentRequest(" A-101 ", BigDecimal.TEN)));

        assertEquals("DUPLICATE_APARTMENT_NUMBER", ex.getErrorCode());
        verify(apartmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void cannotDeactivateApartmentWithActiveHousehold() {
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        when(apartmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(apartment));
        when(householdApartmentRepository.findActiveByApartmentId(5L))
                .thenReturn(Optional.of(new HouseholdApartment()));

        AppException ex = assertThrows(AppException.class, () -> service.deactivateApartment(5L));

        assertEquals("APARTMENT_HAS_ACTIVE_HOUSEHOLD", ex.getErrorCode());
        assertEquals(409, ex.getStatus().value());
        assertTrue(apartment.getIsActive());
    }

    @Test
    void cannotDeactivateApartmentWithTemporaryResident() {
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        when(apartmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(apartment));
        when(householdApartmentRepository.findActiveByApartmentId(5L)).thenReturn(Optional.empty());
        when(residenceChangeRepository.existsTemporaryResident(eq(5L), any())).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> service.deactivateApartment(5L));

        assertEquals("APARTMENT_HAS_TEMPORARY_RESIDENT", ex.getErrorCode());
        assertEquals(409, ex.getStatus().value());
        assertTrue(apartment.getIsActive());
    }

    @Test
    void deactivatesEmptyApartment() {
        Apartment apartment = new Apartment("A-101", BigDecimal.TEN);
        when(apartmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(apartment));
        when(householdApartmentRepository.findActiveByApartmentId(5L)).thenReturn(Optional.empty());

        service.deactivateApartment(5L);

        assertFalse(apartment.getIsActive());
    }
}
