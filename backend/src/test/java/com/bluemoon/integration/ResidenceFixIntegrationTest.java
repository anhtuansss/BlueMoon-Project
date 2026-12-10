package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ResidenceFixIntegrationTest extends IntegrationTestSupport {

    private static final String PLANNED_END = LocalDate.now().plusDays(30).toString();

    @Test
    void plannedTemporaryPeriodCanBeEndedEarlyOnlyOnce() {
        String apartmentId = apartment("A-101");
        String personId = person("Khách tạm trú");
        String changeId = expect(temporary(personId, apartmentId, "TEMPORARY_RESIDENCE", day(10), PLANNED_END), 201)
                .read("$.data.residenceChangeId");
        expectError(deactivate(apartmentId), 409, "APARTMENT_HAS_TEMPORARY_RESIDENT");

        assertEquals(day(0), expect(endChange(changeId, 0), 200).read("$.data.effectiveTo"));
        expectError(endChange(changeId, 0), 409, "RESIDENCE_CHANGE_ALREADY_ENDED");
        expect(deactivate(apartmentId), 200);
    }

    @Test
    void movingOutClosesAbsenceThatWasPlannedToEndLater() {
        String apartmentId = apartment("A-101");
        String householdId = createHousehold(apartmentId, 20);
        String personId = person("Thành viên");
        expect(join(householdId, personId, 20), 201);
        expect(temporary(personId, apartmentId, "TEMPORARY_ABSENCE", day(10), PLANNED_END), 201);

        expect(moveOut(householdId, 2), 200);

        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'TEMPORARY_ABSENCE' "
                + "AND effective_to = ?", day(2)));
    }

    @Test
    void movingOutNeverRewritesAnEndedAbsence() {
        String apartmentId = apartment("A-101");
        String householdId = createHousehold(apartmentId, 30);
        String personId = person("Thành viên");
        expect(join(householdId, personId, 30), 201);
        expect(temporary(personId, apartmentId, "TEMPORARY_ABSENCE", day(20), day(5)), 201);

        expectError(moveOut(householdId, 10), 400, "INVALID_END_DATE");
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'TEMPORARY_ABSENCE' "
                + "AND effective_to = ?", day(5)));
        assertEquals(1, count("SELECT COUNT(*) FROM HouseholdPerson WHERE end_date IS NULL"));

        expect(moveOut(householdId, 5), 200);
    }

    @Test
    void joiningHouseholdEndsTemporaryResidenceAtThatApartment() {
        String apartmentId = apartment("A-101");
        String otherApartmentId = apartment("A-102");
        String householdId = createHousehold(apartmentId, 30);
        String personId = person("Khách tạm trú");
        expect(temporary(personId, apartmentId, "TEMPORARY_RESIDENCE", day(10), PLANNED_END), 201);
        expect(temporary(personId, otherApartmentId, "TEMPORARY_RESIDENCE", day(40), day(30)), 201);

        expectError(join(householdId, personId, 15), 400, "INVALID_START_DATE");
        assertEquals(0, count("SELECT COUNT(*) FROM HouseholdPerson"));

        expect(join(householdId, personId, 2), 201);
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE apartment_id = ? "
                + "AND change_type = 'TEMPORARY_RESIDENCE' AND effective_to = ?", apartmentId, day(2)));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE apartment_id = ? "
                + "AND effective_to = ?", otherApartmentId, day(30)));
    }

    @Test
    void joiningNeverRewritesAnEndedTemporaryResidence() {
        String apartmentId = apartment("A-101");
        String householdId = createHousehold(apartmentId, 30);
        String personId = person("Khách tạm trú");
        expect(temporary(personId, apartmentId, "TEMPORARY_RESIDENCE", day(20), day(5)), 201);

        expectError(join(householdId, personId, 10), 400, "INVALID_START_DATE");
        expect(join(householdId, personId, 5), 201);
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'TEMPORARY_RESIDENCE' "
                + "AND effective_to = ?", day(5)));
    }

    @Test
    void apartmentShowsEveryHouseholdThatLivedThere() {
        String apartmentId = apartment("A-101");
        String path = "/apartments/" + apartmentId + "/households";
        String first = createHousehold(apartmentId, 30);
        expect(moveOut(first, 10), 200);
        String second = createHousehold(apartmentId, 5);

        Response history = expect(get(path, staff), 200);
        assertEquals(second, history.read("$.data[0].householdId"));
        assertNull(history.read("$.data[0].endDate"));
        assertEquals(first, history.read("$.data[1].householdId"));
        assertEquals(day(10), history.read("$.data[1].endDate"));
        expectError(get(path, resident), 403, "FORBIDDEN");
        expectError(get("/apartments/999/households", staff), 404, "APARTMENT_NOT_FOUND");
    }

    @Test
    void deactivatedApartmentCanBeActivatedAgain() {
        String apartmentId = apartment("A-101");
        expect(deactivate(apartmentId), 200);
        expectError(post("/apartments/" + apartmentId + "/activate", resident, null), 403, "FORBIDDEN");
        assertEquals(Boolean.TRUE,
                expect(post("/apartments/" + apartmentId + "/activate", staff, null), 200).read("$.data.isActive"));
        assertEquals(1, count("SELECT COUNT(*) FROM Apartment WHERE is_active"));
    }

    @Test
    void householdCanBeUpdatedByStaffOnly() {
        String householdId = createHousehold(apartment("A-101"), 5);
        String path = "/households/" + householdId;
        Map<String, Object> change = body("householdName", " Hộ mới ", "contactPhone", "0912345678");

        expectError(call("PATCH", path, resident, change), 403, "FORBIDDEN");
        assertEquals("Hộ mới", expect(call("PATCH", path, staff, change), 200).read("$.data.householdName"));
        Response cleared = expect(call("PATCH", path, staff, body("contactPhone", "")), 200);
        assertEquals("Hộ mới", cleared.read("$.data.householdName"));
        assertNull(cleared.read("$.data.contactPhone"));
        expectError(call("PATCH", path, staff, body("householdName", "  ")), 400, "VALIDATION_FAILED");
        expectError(call("PATCH", path, staff, body("contactPhone", "abc")), 400, "VALIDATION_FAILED");
    }

    @Test
    void timestampsAreUtc() {
        String householdId = createHousehold(apartment("A-101"), 5);
        String createdAt = get("/households/" + householdId, staff).read("$.data.createdAt");
        assertTrue(createdAt.endsWith("Z"), createdAt);
        assertTrue(Duration.between(Instant.parse(createdAt), Instant.now()).abs().toMinutes() < 2, createdAt);
        assertEquals(1, count("SELECT COUNT(*) FROM Household "
                + "WHERE ABS(TIMESTAMPDIFF(MINUTE, created_at, UTC_TIMESTAMP())) < 2"));
    }

    @Test
    void malformedRequestsReturnClientErrors() {
        expectError(get("/apartments/abc", staff), 400, "VALIDATION_FAILED");
        expectError(get("/residents?page=x", staff), 400, "VALIDATION_FAILED");
        expectError(post("/households/1/move-out", staff, body("effectiveDate", "31-12-2025")),
                400, "VALIDATION_FAILED");
        expect(call("PUT", "/households/1", staff, null), 405);
        expect(get("/khong-ton-tai", staff), 404);
    }
}
