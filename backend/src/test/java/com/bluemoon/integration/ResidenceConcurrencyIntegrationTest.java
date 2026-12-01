package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Yêu cầu đồng thời trên F02-F04. Cách chạy: xem {@link IntegrationTestSupport}. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ResidenceConcurrencyIntegrationTest extends IntegrationTestSupport {

    private static final int CALLERS = 8;
    private static final int ROUNDS = 30;

    @Test
    void onlyOneHouseholdGetsAnApartment() throws Exception {
        String apartmentId = apartment("R-1");

        assertOneWinner(201, () -> post("/households", staff,
                body("householdName", "Đua", "apartmentId", apartmentId)));
        assertEquals(1, count("SELECT COUNT(*) FROM HouseholdApartment"));
        assertEquals(1, count("SELECT COUNT(*) FROM Household"));
    }

    @Test
    void personJoinsHouseholdOnlyOnce() throws Exception {
        String householdId = createHousehold(apartment("R-1"), 5);
        String who = person("Người đua");

        assertOneWinner(201, () -> join(householdId, who, 1));
        assertEquals(1, count("SELECT COUNT(*) FROM HouseholdPerson"));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE change_type = 'MOVE_IN'"));
    }

    @Test
    void temporaryRecordIsCreatedAndEndedOnlyOnce() throws Exception {
        String apartmentId = apartment("R-1");
        String guest = person("Khách");

        assertOneWinner(201, () -> temporary(guest, apartmentId, "TEMPORARY_RESIDENCE", day(3), null));
        assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange"));

        String changeId = String.valueOf(count("SELECT residence_change_id FROM ResidenceChange"));
        assertOneWinner(200, () -> endChange(changeId, 1));
    }

    @Test
    void closedHouseholdNeverKeepsAMember() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String householdId = createHousehold(apartment("M-" + round), 5);
            String who = person("Đua " + round);

            List<Response> results = together(List.of(
                    () -> join(householdId, who, 0),
                    () -> moveOut(householdId, 0)));

            expect(results.get(1), 200);
            int joined = results.get(0).status();
            if (joined != 201) {
                expectError(results.get(0), 422, "HOUSEHOLD_NOT_ACTIVE");
            }
            assertEquals(0, count("SELECT COUNT(*) FROM HouseholdPerson WHERE household_id = ? "
                    + "AND end_date IS NULL", householdId));
            assertEquals(joined == 201 ? 2 : 0,
                    count("SELECT COUNT(*) FROM ResidenceChange WHERE person_id = ?", who));
        }
    }

    @Test
    void moveOutDoesNotOverwriteAnEndedAbsence() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String apartmentId = apartment("E-" + round);
            String householdId = createHousehold(apartmentId, 10);
            String who = person("Vắng " + round);
            expect(join(householdId, who, 10), 201);
            String changeId = expect(temporary(who, apartmentId, "TEMPORARY_ABSENCE", day(5), null), 201)
                    .read("$.data.residenceChangeId");

            List<Response> results = together(List.of(
                    () -> endChange(changeId, 2),
                    () -> moveOut(householdId, 1)));

            expect(results.get(1), 200);
            int ended = results.get(0).status();
            if (ended != 200) {
                expect(results.get(0), 409);
            }
            // lệnh nào được chấp nhận trước thì ngày kết thúc của lệnh đó được giữ
            assertEquals(1, count("SELECT COUNT(*) FROM ResidenceChange WHERE residence_change_id = ? "
                    + "AND effective_to = ?", changeId, day(ended == 200 ? 2 : 1)));
        }
    }

    @Test
    void apartmentIsNotDeactivatedWithATemporaryResident() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String apartmentId = apartment("D-" + round);
            String guest = person("Khách " + round);

            List<Response> results = together(List.of(
                    () -> temporary(guest, apartmentId, "TEMPORARY_RESIDENCE", day(1), null),
                    () -> deactivate(apartmentId)));

            if (results.get(0).status() == 201) {
                expectError(results.get(1), 409, "APARTMENT_HAS_TEMPORARY_RESIDENT");
            } else {
                expectError(results.get(0), 422, "APARTMENT_NOT_ACTIVE");
                expect(results.get(1), 200);
            }
        }
    }

    /** Đúng một yêu cầu nhận mã thành công, các yêu cầu còn lại nhận 409. */
    private void assertOneWinner(int success, Callable<Response> request) throws Exception {
        List<Integer> expected = new ArrayList<>(Collections.nCopies(CALLERS - 1, 409));
        expected.add(success);
        Collections.sort(expected);

        assertEquals(expected, together(Collections.nCopies(CALLERS, request)).stream()
                .map(Response::status).sorted().toList());
    }
}
