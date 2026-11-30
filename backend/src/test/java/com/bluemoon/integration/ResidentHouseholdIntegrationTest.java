package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** F03 - Quản lý cư dân và hộ gia đình. Cách chạy: xem {@link IntegrationTestSupport}. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ResidentHouseholdIntegrationTest extends IntegrationTestSupport {

    @Test
    void createResidentKeepsVietnameseAndUniqueIdentity() {
        String id = expect(post("/residents", staff, body("fullName", "Nguyễn Thị Ánh", "identityNumber", "",
                "phone", "")), 201).read("$.data.personId");
        // hai hồ sơ cùng để trống CCCD không bị coi là trùng
        expect(post("/residents", staff, body("fullName", "Trần Văn Đức", "identityNumber", "")), 201);

        expect(call("PATCH", "/residents/" + id, staff, body("identityNumber", "012345678901")), 200);
        expectError(post("/residents", staff, body("fullName", "Trùng", "identityNumber", "012345678901")),
                409, "DUPLICATE_IDENTITY_NUMBER");
        expectError(call("PATCH", "/residents/" + id, staff, body("email", "x")), 400, "VALIDATION_FAILED");

        assertEquals("Nguyễn Thị Ánh",
                expect(get("/residents/" + id, staff), 200).<String>read("$.data.fullName"));
        assertEquals(List.of(id), expect(get("/residents?keyword=012345", staff), 200)
                .<List<String>>read("$.data.items[*].personId"));
        assertEquals(6, expect(get("/residents", staff), 200).<Integer>read("$.data.totalElements"));
    }

    @Test
    void residentEditsOnlyOwnContact() {
        Response updated = expect(call("PATCH", "/residents/3", resident, body("phone", "0912345678")), 200);
        assertEquals("0912345678", updated.<String>read("$.data.phone"));
        assertEquals("Test cudan", updated.<String>read("$.data.fullName"));

        expect(call("PATCH", "/residents/3", resident, body("fullName", "Tên khác")), 403);
        expectError(call("PATCH", "/residents/4", resident, body("phone", "0912345678")),
                403, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN");
        expect(get("/residents", resident), 403);
        assertEquals(1, count("SELECT COUNT(*) FROM Person WHERE phone = '0912345678'"));
    }

    @Test
    void createHouseholdAndAddMembers() {
        String apartmentId = apartment("A-101");
        String householdId = createHousehold(apartmentId, 30);

        expectError(post("/households", staff, body("householdName", "Khác", "apartmentId", apartmentId)),
                409, "APARTMENT_ALREADY_OCCUPIED");
        expectError(join(householdId, "3", 31), 400, "INVALID_START_DATE");
        Response added = expect(join(householdId, "3", 20), 201);
        assertEquals(1, added.<Integer>read("$.data.memberCount"));
        expectError(join(householdId, "3", 20), 409, "PERSON_ALREADY_IN_HOUSEHOLD");
        expectError(join(householdId, "999", 20), 404, "RESIDENT_NOT_FOUND");

        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE person_id = 3 "
                + "AND change_type = 'MOVE_IN' AND effective_from = ? AND recorded_by = 2", day(20)));
        assertEquals(List.of(householdId), expect(get("/households", staff), 200)
                .<List<String>>read("$.data.items[*].householdId"));
    }

    @Test
    void myResidenceReflectsCurrentHome() {
        String apartmentId = apartment("A-101");
        String householdId = createHousehold(apartmentId, 10);
        expect(join(householdId, "3", 10), 201);

        Response home = expect(get("/me/residence", resident), 200);
        assertEquals("A-101", home.<String>read("$.data.apartment.apartmentNumber"));
        assertEquals(householdId, home.<String>read("$.data.household.householdId"));

        Response none = expect(get("/me/residence", otherResident), 200);
        assertEquals("4", none.<String>read("$.data.resident.personId"));
        assertNull(none.read("$.data.apartment"));

        expect(get("/me/residence", staff), 403);
        expect(moveOut(householdId, 1), 200);
        assertNull(expect(get("/me/residence", resident), 200).read("$.data.apartment"));
        expectError(get("/apartments/" + apartmentId, resident), 403, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN");
    }

    @Test
    void residentCannotUseHouseholdApi() {
        String householdId = createHousehold(apartment("A-101"), 10);
        expect(join(householdId, "3", 10), 201);
        String path = "/households/" + householdId;

        expect(get("/households", resident), 403);
        expect(get(path, resident), 403);
        expect(get(path + "/history", resident), 403);
        expect(post(path + "/members", resident, body("personId", "4")), 403);
        expect(post(path + "/move-out", resident, body()), 403);
        expect(post(path + "/members/3/move-out", resident, body()), 403);
        assertEquals(1, count("SELECT COUNT(*) FROM HouseholdPerson WHERE end_date IS NULL"));
    }
}
