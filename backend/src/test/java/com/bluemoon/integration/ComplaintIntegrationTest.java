package com.bluemoon.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** F09 chạy trên MySQL thật: phân quyền, phạm vi cư dân, vòng đời trạng thái. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class ComplaintIntegrationTest extends IntegrationTestSupport {

    @BeforeEach
    void clearComplaints() {
        // resetData() của lớp nền không xóa bảng này
        jdbc.execute("DELETE FROM Complaint");
    }

    private String send(String token, String title) {
        return expect(post("/complaints", token, body("title", title, "content", "Nội dung " + title)), 201)
                .read("$.data.complaintId");
    }

    private Response update(String id, String token, String status, String response) {
        return call("PATCH", "/complaints/" + id, token, body("status", status, "responseContent", response));
    }

    private int total(String query, String token) {
        return expect(get("/complaints" + query, token), 200).read("$.data.totalElements");
    }

    @Test
    void residentOnlySeesOwnComplaints() {
        String mine = send(resident, "Mất nước");
        String theirs = send(otherResident, "Thang máy hỏng");

        assertEquals(1, total("", resident));
        assertEquals(2, total("", staff));
        expect(get("/complaints/" + mine, resident), 200);
        expectError(get("/complaints/" + theirs, resident), 404, "COMPLAINT_NOT_FOUND");
    }

    @Test
    void onlyResidentsSendAndOnlyStaffProcess() {
        String id = send(resident, "Mất điện");

        expect(post("/complaints", staff, body("title", "a", "content", "b")), 403);
        expect(update(id, resident, "RESOLVED", "tự đóng"), 403);
        expect(get("/complaints", null), 401);
    }

    @Test
    void rejectsBlankOrTooLongInput() {
        expectError(post("/complaints", resident, body("title", " ", "content", "x")), 400, "VALIDATION_FAILED");
        expectError(post("/complaints", resident, body("title", "x".repeat(201), "content", "x")),
                400, "VALIDATION_FAILED");
    }

    @Test
    void followsStatusLifecycle() {
        String id = send(resident, "Ồn ào");

        expectError(update(id, staff, "NEW", null), 422, "INVALID_COMPLAINT_STATUS");
        expectError(update(id, staff, "RESOLVED", "  "), 422, "COMPLAINT_RESPONSE_REQUIRED");
        expect(update(id, staff, "IN_PROGRESS", null), 200);
        Response resolved = expect(update(id, bqt, "RESOLVED", "Đã nhắc nhở"), 200);
        assertEquals("Test bqt", resolved.<String>read("$.data.respondedByName"));
        expectError(update(id, bqt, "IN_PROGRESS", "mở lại"), 409, "COMPLAINT_ALREADY_RESOLVED");

        Response seenByResident = get("/complaints/" + id, resident);
        assertEquals("RESOLVED", seenByResident.<String>read("$.data.status"));
        assertEquals("Đã nhắc nhở", seenByResident.<String>read("$.data.responseContent"));
    }

    @Test
    void filtersByStatusAndKeyword() {
        send(resident, "Mất nước");
        String other = send(otherResident, "Thang máy hỏng");
        expect(update(other, staff, "IN_PROGRESS", null), 200);

        assertEquals(1, total("?status=IN_PROGRESS", staff));
        assertEquals(1, total("?keyword=cudan2", staff));
        // Từ khóa không được mở rộng phạm vi của cư dân
        assertEquals(0, total("?keyword=cudan2", resident));
    }
}
