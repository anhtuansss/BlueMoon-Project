package com.bluemoon.service.impl;

import com.bluemoon.dto.request.CreateResidentRequest;
import com.bluemoon.dto.request.UpdateResidentRequest;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.ApartmentRepository;
import com.bluemoon.repository.HouseholdPersonRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResidentServiceImplTest {

    @Mock PersonRepository personRepository;
    @Mock HouseholdPersonRepository householdPersonRepository;
    @Mock ApartmentRepository apartmentRepository;
    @Mock ApartmentQueryService apartmentQueryService;
    @Mock com.bluemoon.repository.AccountRepository accountRepository;
    @Mock org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @InjectMocks ResidentServiceImpl service;

    private final UserPrincipal staff = new UserPrincipal(1L, 1L, "nv", "", "NV");
    private final UserPrincipal resident = new UserPrincipal(2L, 20L, "cudan", "", "RESIDENT");

    private Person ownProfile() {
        Person person = new Person("Nguyễn A", "0900000000", "a@example.com", "001");
        person.setPersonId(20L);
        when(personRepository.findById(20L)).thenReturn(Optional.of(person));
        return person;
    }

    @Test
    void residentCannotReadOrUpdateOtherProfiles() {
        assertEquals("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                assertThrows(AppException.class, () -> service.getResidentById(resident, 21L)).getErrorCode());
        assertThrows(AppException.class, () -> service.updateResident(resident, 21L, new UpdateResidentRequest()));
        verifyNoInteractions(personRepository);
    }

    @Test
    void residentMayUpdateContactOnly() {
        Person person = ownProfile();

        service.updateResident(resident, 20L, new UpdateResidentRequest("Nguyễn A", "0911111111", null, null));

        assertEquals("0911111111", person.getPhone());
        assertEquals("a@example.com", person.getEmail());
        assertEquals("001", person.getIdentityNumber());
    }

    @Test
    void residentChangingEmailNeedsCurrentPassword() {
        Person person = ownProfile();
        UpdateResidentRequest noPassword = new UpdateResidentRequest(null, null, "moi@example.com", null);

        AppException ex = assertThrows(AppException.class, () -> service.updateResident(resident, 20L, noPassword));
        assertEquals("CURRENT_PASSWORD_REQUIRED", ex.getErrorCode());
        assertEquals("a@example.com", person.getEmail());

        com.bluemoon.entity.Account account = new com.bluemoon.entity.Account();
        account.setPasswordHash("hash");
        when(accountRepository.findById(2L)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("sai", "hash")).thenReturn(false);
        when(passwordEncoder.matches("dung", "hash")).thenReturn(true);

        UpdateResidentRequest wrong = new UpdateResidentRequest(null, null, "moi@example.com", null);
        wrong.setCurrentPassword("sai");
        assertThrows(AppException.class, () -> service.updateResident(resident, 20L, wrong));
        assertEquals("a@example.com", person.getEmail());

        UpdateResidentRequest right = new UpdateResidentRequest(null, null, "moi@example.com", null);
        right.setCurrentPassword("dung");
        service.updateResident(resident, 20L, right);
        assertEquals("moi@example.com", person.getEmail());
    }

    @Test
    void residentCannotChangeIdentity() {
        Person person = ownProfile();

        AppException ex = assertThrows(AppException.class, () -> service.updateResident(
                resident, 20L, new UpdateResidentRequest(null, null, null, "999")));

        assertEquals(403, ex.getStatus().value());
        assertEquals("001", person.getIdentityNumber());
    }

    @Test
    void duplicateIdentityNumberIsRejectedOnUpdate() {
        ownProfile();
        when(personRepository.existsByIdentityNumber("002")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> service.updateResident(
                staff, 20L, new UpdateResidentRequest(null, null, null, "002")));

        assertEquals("DUPLICATE_IDENTITY_NUMBER", ex.getErrorCode());
    }

    @Test
    void blankOptionalFieldsAreStoredAsNull() {
        ArgumentCaptor<Person> saved = ArgumentCaptor.forClass(Person.class);
        when(personRepository.saveAndFlush(saved.capture())).thenAnswer(i -> i.getArgument(0));

        ResidentDto dto = service.createResident(new CreateResidentRequest(" Trần B ", "", "  ", ""));

        assertEquals("Trần B", dto.getFullName());
        assertNull(saved.getValue().getPhone());
        assertNull(saved.getValue().getEmail());
        assertNull(saved.getValue().getIdentityNumber());
        verify(personRepository, never()).existsByIdentityNumber(any());
    }
}
