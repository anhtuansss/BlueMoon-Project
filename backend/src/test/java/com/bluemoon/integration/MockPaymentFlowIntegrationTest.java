package com.bluemoon.integration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Demo thanh toán giả lập chạy end-to-end trên MySQL thật: QR demo -> mock webhook -> đối soát ->
 * Payment/PaymentRequest/BankTransaction/FeeObligation -> đảo phiếu thu. Không cần khóa hay tài khoản ngân hàng thật.
 */
class MockPaymentFlowIntegrationTest extends IntegrationTestSupport {

    @Test
    void mockTransferScenariosGoThroughRealReconciliation() {
        apartment("B-101");
        String feeTypeId = String.valueOf(count("SELECT fee_type_id FROM FeeType ORDER BY default_unit_price LIMIT 1"));
        expect(post("/fee-campaigns", staff, body("feeTypeId", feeTypeId, "campaignName", "Phí demo", "feePeriod", "2026-11",
                "collectionStartDate", "2026-11-01", "dueDate", "2026-11-30")), 201);
        int obligationId = count("SELECT obligation_id FROM FeeObligation");
        int amount = count("SELECT amount_due FROM FeeObligation");

        // QR demo: có nhãn, không có tài khoản nhận tiền, không có ảnh QR thật.
        Response qr = expect(post("/fee-obligations/" + obligationId + "/payment-requests", staff, body()), 201);
        String reference = qr.read("$.data.paymentReference");
        // Contract: ID luôn là chuỗi, và khóa QR gọi là paymentRequestId.
        Object id = qr.read("$.data.id");
        assertTrue(id instanceof String, "id phải là chuỗi: " + id);
        assertEquals(id, qr.read("$.data.paymentRequestId"));
        assertEquals(true, qr.<Boolean>read("$.data.demo"));
        assertEquals("DEMO - KHÔNG THANH TOÁN THẬT", qr.read("$.data.demoNotice"));
        assertNull(qr.read("$.data.qrCodeUrl"));
        assertNull(qr.read("$.data.accountNumber"));
        assertNull(qr.read("$.data.bankId"));

        // Mock webhook phải đăng nhập BQT/NV.
        int anonymous = post("/integrations/sepay/mock-webhook", null,
                body("transactionId", "E2E-0", "amount", amount, "content", reference)).status();
        assertEquals(401, anonymous);
        assertEquals(0, count("SELECT COUNT(*) FROM BankTransaction"));

        // 1) Sai số tiền: giao dịch được lưu là INVALID, công nợ không đổi.
        expect(post("/integrations/sepay/mock-webhook", staff,
                body("transactionId", "E2E-1", "amount", amount - 1000, "content", reference)), 200);
        assertEquals("INVALID", status("E2E-1"));
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'UNPAID'"));
        assertEquals(0, count("SELECT COUNT(*) FROM Payment"));

        // 2) Không khớp mã tham chiếu: UNMATCHED.
        expect(post("/integrations/sepay/mock-webhook", staff,
                body("transactionId", "E2E-2", "amount", amount, "content", "chuyen tien khong ghi ma")), 200);
        assertEquals("UNMATCHED", status("E2E-2"));
        assertEquals(0, count("SELECT COUNT(*) FROM Payment"));
        assertEquals(1, count("SELECT COUNT(*) FROM PaymentRequest WHERE status = 'PENDING'"));

        // 3) Thành công: tạo Payment QR/AUTOMATIC, request MATCHED, công nợ PAID, giao dịch gắn payment_id.
        expect(post("/integrations/sepay/mock-webhook", staff,
                body("transactionId", "E2E-3", "amount", amount, "content", "CK " + reference + " nop phi")), 200);
        assertEquals("MATCHED", status("E2E-3"));
        assertEquals(1, count("SELECT COUNT(*) FROM Payment WHERE payment_status = 'CONFIRMED' AND payment_method = 'QR' "
                + "AND payment_source = 'AUTOMATIC' AND payment_request_id IS NOT NULL AND obligation_id = ?", obligationId));
        assertEquals(1, count("SELECT COUNT(*) FROM PaymentRequest WHERE status = 'MATCHED' AND matched_at IS NOT NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'PAID'"));
        assertEquals(1, count("SELECT COUNT(*) FROM BankTransaction WHERE processing_status = 'MATCHED' AND payment_id IS NOT NULL"));

        // 4) Giao dịch trùng: bị từ chối, không ghi nhận lần hai.
        expectError(post("/integrations/sepay/mock-webhook", staff,
                body("transactionId", "E2E-3", "amount", amount, "content", reference)), 409, "DUPLICATE_TRANSACTION");
        // Cùng mã tham chiếu nhưng giao dịch mới sau khi đã thanh toán: không còn yêu cầu PENDING nên không tạo thêm Payment.
        expect(post("/integrations/sepay/mock-webhook", staff,
                body("transactionId", "E2E-4", "amount", amount, "content", reference)), 200);
        assertEquals("UNMATCHED", status("E2E-4"));
        assertEquals(1, count("SELECT COUNT(*) FROM Payment"));
        assertEquals(4, count("SELECT COUNT(*) FROM BankTransaction"));

        // 5) Đảo phiếu thu: chỉ BQT, bắt buộc lý do, công nợ quay lại UNPAID, không đảo hai lần.
        int paymentId = count("SELECT payment_id FROM Payment");
        expect(post("/payments/" + paymentId + "/reverse", staff, body("reason", "Nhập nhầm")), 403);
        expectError(post("/payments/" + paymentId + "/reverse", bqt, body("reason", " ")), 400, "VALIDATION_FAILED");
        expect(post("/payments/" + paymentId + "/reverse", bqt, body("reason", "Demo đảo phiếu")), 200);
        assertEquals(1, count("SELECT COUNT(*) FROM Payment WHERE payment_status = 'REVERSED' AND reversal_reason IS NOT NULL"));
        // Hết hạn thu thì F05 đặt lại là OVERDUE, chưa hết hạn thì UNPAID: miễn là không còn PAID.
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status IN ('UNPAID', 'OVERDUE')"));
        expectError(post("/payments/" + paymentId + "/reverse", bqt, body("reason", "lần hai")), 409, "PAYMENT_ALREADY_REVERSED");
        assertNotNull(get("/payments/" + paymentId, staff).read("$.data.reversedAt"));
    }

    private String status(String externalId) {
        return jdbc.queryForObject("SELECT processing_status FROM BankTransaction WHERE external_transaction_id = ?",
                String.class, externalId);
    }
}
