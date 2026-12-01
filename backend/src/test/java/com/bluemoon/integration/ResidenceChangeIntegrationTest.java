package com.bluemoon.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** F04 - Biến động cư trú. Cách chạy: xem {@link IntegrationTestSupport}. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ResidenceChangeIntegrationTest extends IntegrationTestSupport {

    private String apartmentId;
    private String householdId;
    private String first;
    private String second;
    private String guest;

    /** Hộ ở từ 30 ngày trước, thành viên first (từ 20 ngày) và second (từ 10 ngày). */
    @BeforeEach
    void occupiedApartment() {
        apartmentId = apartment("F-401");
        householdId = createHousehold(apartmentId, 30);
        first = person("Thành viên một");
        second = person("Thành viên hai");
        guest = person("Khách tạm trú");
        expect(join(householdId, first, 20), 201);
        expect(join(householdId, second, 10), 201);
    }

    @Test
    void validatesTemporaryRecords() {
        for (String type : List.of("MOVE_IN", "MOVE_OUT", "UNKNOWN")) {
            expectError(temporary(first, apartmentId, type, day(1), null), 400, "INVALID_CHANGE_TYPE");
        }
        expectError(get("/residence-changes?changeType=UNKNOWN", staff), 400, "INVALID_CHANGE_TYPE");
        expectError(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(-1), null), 400, "INVALID_START_DATE");
        expectError(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(2), day(3)), 400, "INVALID_END_DATE");
        expectError(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(25), null), 400, "INVALID_START_DATE");
        expectError(temporary(guest, apartmentId, "TEMPORARY_ABSENCE", day(2), null),
                422, "PERSON_NOT_RESIDING_IN_APARTMENT");
        expectError(temporary(first, apartmentId, "TEMPORARY_RESIDENCE", day(2), null),
                409, "PERSON_ALREADY_RESIDES_IN_APARTMENT");
        assertEquals(0, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type LIKE 'TEMPORARY%'"));
    }

    @Test
    void rejectsOverlappingPeriods() {
        Response open = expect(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(5), null), 201);
        assertEquals("2", open.<String>read("$.data.recordedBy"));
        assertNull(open.read("$.data.effectiveTo"));

        expectError(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(3), null),
                409, "RESIDENCE_PERIOD_OVERLAP");
        // khoảng đã đóng, kết thúc đúng ngày khoảng sau bắt đầu thì không chồng lấn
        expect(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(8), day(5)), 201);

        expect(temporary(guest, apartmentId, "TEMPORARY_RESIDENCE", day(4), null), 201);
        expectError(temporary(guest, apartment("F-402"), "TEMPORARY_RESIDENCE", day(2), null),
                409, "RESIDENCE_PERIOD_OVERLAP");
    }

    @Test
    void historyCanOnlyBeClosedOnce() {
        String changeId = expect(temporary(guest, apartmentId, "TEMPORARY_RESIDENCE", day(4), null), 201)
                .read("$.data.residenceChangeId");
        expectError(endChange(changeId, 5), 400, "INVALID_END_DATE");
        expectError(endChange(changeId, -2), 400, "INVALID_END_DATE");
        expect(endChange(changeId, 2), 200);

        expect(endChange(changeId, 1), 409);
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE residence_change_id = ? "
                + "AND effective_to = ?", changeId, day(2)));
        expectError(endChange("99999", 1), 404, "RESIDENCE_CHANGE_NOT_FOUND");

        String moveIn = expect(get("/residence-changes?changeType=MOVE_IN&personId=" + first, staff), 200)
                .read("$.data.items[0].residenceChangeId");
        expectError(endChange(moveIn, 1), 422, "INVALID_CHANGE_TYPE");
    }

    @Test
    void removeOneMember() {
        String path = "/households/" + householdId + "/members/";
        expectError(post(path + guest + "/move-out", staff, body()), 404, "MEMBER_NOT_IN_HOUSEHOLD");
        expectError(post(path + second + "/move-out", staff, body("effectiveDate", day(11))),
                400, "INVALID_END_DATE");

        Response removed = expect(post(path + second + "/move-out", staff, body("effectiveDate", day(3))), 200);
        assertEquals(1, removed.<Integer>read("$.data.memberCount"));
        assertEquals(true, removed.<Boolean>read("$.data.isActive"));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE person_id = ? "
                + "AND change_type = 'MOVE_OUT' AND effective_from = ?", second, day(3)));
        expectError(post(path + second + "/move-out", staff, body()), 404, "MEMBER_NOT_IN_HOUSEHOLD");

        String other = createHousehold(apartment("F-402"), 30);
        expectError(join(other, second, 4), 409, "RESIDENCE_PERIOD_OVERLAP");
        expect(join(other, second, 3), 201);
    }

    @Test
    void failedHouseholdMoveOutChangesNothing() {
        expect(temporary(second, apartmentId, "TEMPORARY_ABSENCE", day(5), null), 201);

        // ngày hợp lệ với thành viên một nhưng trước lúc thành viên hai tạm vắng
        expectError(moveOut(householdId, 6), 400, "INVALID_END_DATE");

        assertEquals(2, count("SELECT COUNT(*) FROM HouseholdPerson WHERE end_date IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM HouseholdApartment WHERE end_date IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM Household WHERE is_active"));
        assertEquals(0, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'MOVE_OUT'"));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE effective_to IS NULL "
                + "AND change_type = 'TEMPORARY_ABSENCE'"));
    }

    @Test
    void householdMoveOutEndsEverythingAndKeepsHistory() {
        expect(temporary(first, apartmentId, "TEMPORARY_ABSENCE", day(5), null), 201);

        Response closed = expect(moveOut(householdId, 1), 200);
        assertEquals(false, closed.<Boolean>read("$.data.isActive"));
        assertEquals(0, closed.<Integer>read("$.data.memberCount"));
        assertNull(closed.read("$.data.apartmentId"));
        assertEquals(2, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'MOVE_OUT'"));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'TEMPORARY_ABSENCE' "
                + "AND effective_to = ?", day(1)));

        expectError(moveOut(householdId, 0), 422, "HOUSEHOLD_NOT_ACTIVE");
        expectError(join(householdId, guest, 0), 422, "HOUSEHOLD_NOT_ACTIVE");

        Response history = expect(get("/households/" + householdId + "/history", staff), 200);
        assertEquals(List.of(day(1)), history.<List<String>>read("$.data.apartments[*].endDate"));
        assertEquals(List.of(day(1), day(1)), history.<List<String>>read("$.data.members[*].endDate"));
        expectError(get("/households/99999/history", staff), 404, "HOUSEHOLD_NOT_FOUND");

        expectError(post("/households", staff, body("householdName", "Quá sớm", "apartmentId", apartmentId,
                "startDate", day(2))), 409, "RESIDENCE_PERIOD_OVERLAP");
        expect(join(createHousehold(apartmentId, 1), first, 1), 201);
    }

    @Test
    void searchFiltersAndRoles() {
        Response byApartment = expect(get("/residence-changes?changeType=MOVE_IN&apartmentId=" + apartmentId, bqt), 200);
        assertEquals(2, byApartment.<Integer>read("$.data.totalElements"));
        assertEquals(List.of("Thành viên một"), expect(get("/residence-changes?personId=" + first, staff), 200)
                .<List<String>>read("$.data.items[*].personName"));

        expect(get("/residence-changes", resident), 403);
        expect(post("/residence-changes", resident, body("personId", guest, "apartmentId", apartmentId,
                "changeType", "TEMPORARY_RESIDENCE", "effectiveFrom", day(1))), 403);
        expect(post("/residence-changes/1/end", resident, body("effectiveTo", day(0))), 403);
    }
}
