package com.bluemoon.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * F05: BQT điều chỉnh số tiền nghĩa vụ phí, mỗi lần ghi một dòng FeeObligationHistory.
 * Chạy khi có biến môi trường BLUEMOON_IT_DB_PORT.
 */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class FeeObligationAdjustmentIntegrationTest extends IntegrationTestSupport {

    private int obligationId;
    private int amount;

    @BeforeEach
    void createObligation() {
        createHousehold(apartment("C-101"), 60);
        String feeTypeId = String.valueOf(count("SELECT fee_type_id FROM FeeType ORDER BY default_unit_price LIMIT 1"));
        expect(post("/fee-campaigns", staff, body("feeTypeId", feeTypeId, "campaignName", "Phí điều chỉnh",
                "feePeriod", "2026-11", "collectionStartDate", "2026-11-01", "dueDate", "2026-11-30")), 201);
        obligationId = count("SELECT obligation_id FROM FeeObligation");
        amount = count("SELECT amount_due FROM FeeObligation");
    }

    private Response adjust(String token, Object newAmountDue, String reason) {
        return call("PATCH", "/fee-obligations/" + obligationId + "/amount", token,
                body("newAmountDue", newAmountDue, "reason", reason));
    }

    private int historyRows() {
        return count("SELECT COUNT(*) FROM FeeObligationHistory");
    }

    @Test
    void bqtAdjustsAmountAndWritesExactlyOneHistoryRow() {
        int newAmount = amount + 50000;
        Response adjusted = expect(adjust(bqt, newAmount, "Tăng do đo lại diện tích"), 200);
        assertEquals(newAmount, adjusted.<Integer>read("$.data.amountDue"));
        assertEquals(newAmount, count("SELECT amount_due FROM FeeObligation WHERE obligation_id = ?", obligationId));

        assertEquals(1, historyRows());
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligationHistory WHERE obligation_id = ? AND old_amount_due = ? "
                        + "AND new_amount_due = ? AND old_unit_price = new_unit_price AND changed_by = 1 "
                        + "AND resolution_status = 'NOT_REQUIRED' AND reason = 'Tăng do đo lại diện tích'",
                obligationId, amount, newAmount));

        // BQT và NV xem được lịch sử
        Response history = expect(get("/fee-obligations/" + obligationId + "/history", staff), 200);
        assertEquals(List.of(newAmount), history.<List<Integer>>read("$.data[*].newAmountDue"));
        assertEquals("bqt", history.read("$.data[0].changedByUsername"));
        expect(get("/fee-obligations/" + obligationId + "/history", bqt), 200);
    }

    @Test
    void staffAndResidentCannotAdjustAndResidentCannotReadHistory() {
        expect(adjust(staff, amount - 1000, "NV thử sửa"), 403);
        expect(adjust(resident, amount - 1000, "Cư dân thử sửa"), 403);
        expect(get("/fee-obligations/" + obligationId + "/history", resident), 403);
        assertEquals(0, historyRows());
        assertEquals(amount, count("SELECT amount_due FROM FeeObligation"));
    }

    @Test
    void paidObligationIsRejected() {
        jdbc.update("UPDATE FeeObligation SET payment_status = 'PAID' WHERE obligation_id = ?", obligationId);
        expectError(adjust(bqt, amount - 1000, "Sửa sau khi đã đóng"), 409, "OBLIGATION_ALREADY_PAID");
        assertEquals(0, historyRows());
    }

    @Test
    void missingOrBlankReasonIsRejected() {
        expectError(call("PATCH", "/fee-obligations/" + obligationId + "/amount", bqt,
                body("newAmountDue", amount - 1000)), 400, "VALIDATION_FAILED");
        expectError(adjust(bqt, amount - 1000, "   "), 400, "VALIDATION_FAILED");
        assertEquals(0, historyRows());
    }

    @Test
    void unchangedAmountIsRejected() {
        expectError(adjust(bqt, amount, "Không đổi gì"), 400, "AMOUNT_UNCHANGED");
        assertEquals(0, historyRows());
    }

    @Test
    void pendingQrPaymentRequestBlocksAdjustment() {
        expect(post("/fee-obligations/" + obligationId + "/payment-requests", staff, body()), 201);
        expectError(adjust(bqt, amount - 1000, "Sửa khi QR đang chờ"), 409, "PENDING_PAYMENT_REQUEST_EXISTS");
        assertEquals(0, historyRows());
        assertEquals(amount, count("SELECT amount_due FROM FeeObligation"));
    }

    @Test
    void expiredQrStillPendingDoesNotBlockAdjustment() {
        expect(post("/fee-obligations/" + obligationId + "/payment-requests", staff, body()), 201);
        jdbc.update("UPDATE PaymentRequest SET created_at = '2020-01-01 00:00:00', expires_at = '2020-01-01 00:30:00'");

        expect(adjust(bqt, amount + 1000, "Sửa sau khi QR hết hạn"), 200);
        assertEquals(1, historyRows());
        assertEquals(1, count("SELECT COUNT(*) FROM PaymentRequest WHERE status = 'EXPIRED'"));
    }
}
