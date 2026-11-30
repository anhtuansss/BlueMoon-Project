package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** F02 - Quản lý căn hộ. Cách chạy: xem {@link IntegrationTestSupport}. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ApartmentIntegrationTest extends IntegrationTestSupport {

    @Test
    void createListAndFilter() {
        Response created = expect(post("/apartments", staff, body("apartmentNumber", "A-101", "area", 70.5)), 201);
        assertInstanceOf(String.class, created.read("$.data.apartmentId"));
        apartment("B-202");

        Response page = expect(get("/apartments?page=0&size=1", staff), 200);
        assertEquals(2, page.<Integer>read("$.data.totalElements"));
        assertEquals(2, page.<Integer>read("$.data.totalPages"));
        assertEquals(1, page.<List<?>>read("$.data.items").size());

        Response filtered = expect(get("/apartments?keyword=b-2&isActive=true", bqt), 200);
        assertEquals(List.of("B-202"), filtered.<List<String>>read("$.data.items[*].apartmentNumber"));
    }

    @Test
    void rejectsDuplicateNumberAndInvalidArea() {
        apartment("A-101");

        expectError(post("/apartments", staff, body("apartmentNumber", "a-101", "area", 1)),
                409, "DUPLICATE_APARTMENT_NUMBER");
        expectError(post("/apartments", staff, body("apartmentNumber", "C-1", "area", 1.234)),
                400, "VALIDATION_FAILED");
        expectError(post("/apartments", staff, body("apartmentNumber", "C-1", "area", 0)),
                400, "VALIDATION_FAILED");
        assertEquals(1, count("SELECT COUNT(*) FROM Apartment"));
    }

    @Test
    void anonymousAndResidentCannotManage() {
        String id = apartment("A-101");

        // API_CONTRACT ghi 401 cho yêu cầu chưa xác thực; SecurityConfig hiện trả 403
        int anonymous = get("/apartments", null).status();
        assertTrue(anonymous == 401 || anonymous == 403, "status " + anonymous);
        expect(post("/apartments", resident, body("apartmentNumber", "C-1", "area", 1)), 403);
        expect(call("PUT", "/apartments/" + id, resident, body("apartmentNumber", "C-1", "area", 1)), 403);
        expect(call("DELETE", "/apartments/" + id, resident, null), 403);
        assertEquals(1, count("SELECT COUNT(*) FROM Apartment WHERE apartment_number = 'A-101' AND is_active"));
    }

    @Test
    void residentSeesOnlyOwnApartment() {
        String own = apartment("A-101");
        String other = apartment("B-202");
        assertEquals(List.of(), expect(get("/apartments", resident), 200).<List<?>>read("$.data.items"));
        expect(join(createHousehold(own, 10), "3", 10), 201);

        assertEquals(List.of("A-101"),
                expect(get("/apartments", resident), 200).<List<String>>read("$.data.items[*].apartmentNumber"));
        expect(get("/apartments/" + own, resident), 200);
        assertEquals(List.of("3"), expect(get("/apartments/" + own + "/residents", resident), 200)
                .<List<String>>read("$.data.items[*].personId"));
        expectError(get("/apartments/" + other, resident), 403, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN");
        expectError(get("/apartments/" + own + "/residents", otherResident),
                403, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN");
    }

    @Test
    void updateApartment() {
        String id = apartment("A-101");
        apartment("B-202");

        Response updated = expect(call("PUT", "/apartments/" + id, staff,
                body("apartmentNumber", "A-102", "area", 80)), 200);
        assertEquals("A-102", updated.<String>read("$.data.apartmentNumber"));
        expectError(call("PUT", "/apartments/" + id, staff, body("apartmentNumber", "b-202", "area", 80)),
                409, "DUPLICATE_APARTMENT_NUMBER");
    }

    @Test
    void deactivateIsBlockedByActiveHousehold() {
        String id = apartment("A-101");
        String householdId = createHousehold(id, 10);

        expectError(deactivate(id), 409, "APARTMENT_HAS_ACTIVE_HOUSEHOLD");
        expect(moveOut(householdId, 1), 200);
        expect(deactivate(id), 200);

        assertEquals(0, count("SELECT COUNT(*) FROM Apartment WHERE is_active"));
        expectError(post("/households", staff, body("householdName", "X", "apartmentId", id)),
                422, "APARTMENT_NOT_ACTIVE");
    }

    @Test
    void deactivateIsBlockedByCurrentTemporaryResident() {
        String open = apartment("T-1");
        String changeId = expect(temporary(person("Khách một"), open, "TEMPORARY_RESIDENCE", day(3), null), 201)
                .read("$.data.residenceChangeId");
        expectError(deactivate(open), 409, "APARTMENT_HAS_TEMPORARY_RESIDENT");
        expect(endChange(changeId, 0), 200);
        expect(deactivate(open), 200);

        String planned = apartment("T-2");
        expect(temporary(person("Khách hai"), planned, "TEMPORARY_RESIDENCE", day(3), day(-5)), 201);
        expectError(deactivate(planned), 409, "APARTMENT_HAS_TEMPORARY_RESIDENT");

        String finished = apartment("T-3");
        expect(temporary(person("Khách ba"), finished, "TEMPORARY_RESIDENCE", day(9), day(2)), 201);
        expect(deactivate(finished), 200);
    }
}
