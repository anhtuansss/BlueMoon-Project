package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Thanh toán QR chạy end-to-end trên MySQL thật: QR -> webhook SePay (API key) -> đối soát ->
 * Payment/PaymentRequest/BankTransaction/FeeObligation -> hủy phiếu thu. Khóa và tài khoản chỉ là giá trị test.
 */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class SepayPaymentFlowIntegrationTest extends IntegrationTestSupport {

    @Test
    void sepayTransferScenariosGoThroughReconciliation() {
        createHousehold(apartment("B-101"), 60);
        String feeTypeId = String.valueOf(count("SELECT fee_type_id FROM FeeType ORDER BY default_unit_price LIMIT 1"));
        expect(post("/fee-campaigns", staff, body("feeTypeId", feeTypeId, "campaignName", "Phí demo", "feePeriod", "2026-11",
                "collectionStartDate", "2026-11-01", "dueDate", "2026-11-30")), 201);
        int obligationId = count("SELECT obligation_id FROM FeeObligation");
        int amount = count("SELECT amount_due FROM FeeObligation");

        // QR: trả đúng tài khoản nhận đã cấu hình và ảnh VietQR.
        Response qr = expect(post("/fee-obligations/" + obligationId + "/payment-requests", staff, body()), 201);
        String reference = qr.read("$.data.paymentReference");
        // Contract: ID luôn là chuỗi, và khóa QR gọi là paymentRequestId.
        Object id = qr.read("$.data.id");
        assertTrue(id instanceof String, "id phải là chuỗi: " + id);
        assertEquals(id, qr.read("$.data.paymentRequestId"));
        assertEquals(SEPAY_TEST_ACCOUNT, qr.read("$.data.accountNumber"));
        assertEquals("TESTBANK", qr.read("$.data.bankId"));
        assertTrue(qr.<String>read("$.data.qrCodeUrl").startsWith("https://img.vietqr.io/image/TESTBANK-" + SEPAY_TEST_ACCOUNT));

        // Webhook thiếu hoặc sai API key: 401, không lưu gì. Đường dẫn giả lập cũ không còn.
        assertEquals(401, post("/integrations/sepay/webhook", null, body("id", 1, "transferAmount", amount)).status());
        assertEquals(401, send401WrongKey(amount));
        assertTrue(post("/integrations/sepay/mock-webhook", staff, body()).status() >= 400);
        assertEquals(0, count("SELECT COUNT(*) FROM BankTransaction"));

        // 1) Sai số tiền: giao dịch được lưu là INVALID, công nợ không đổi.
        expect(sepayWebhook(9001, amount - 1000, reference), 200);
        assertEquals("INVALID", status("9001"));
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'UNPAID'"));
        assertEquals(0, count("SELECT COUNT(*) FROM Payment"));

        // 2) Không khớp mã tham chiếu: UNMATCHED.
        expect(sepayWebhook(9002, amount, "chuyen tien khong ghi ma"), 200);
        assertEquals("UNMATCHED", status("9002"));
        assertEquals(0, count("SELECT COUNT(*) FROM Payment"));
        assertEquals(1, count("SELECT COUNT(*) FROM PaymentRequest WHERE status = 'PENDING'"));

        // 3) Thành công: tạo Payment QR/AUTOMATIC, request MATCHED, công nợ PAID, giao dịch gắn payment_id.
        expect(sepayWebhook(9003, amount, "CK " + reference + " nop phi"), 200);
        assertEquals("MATCHED", status("9003"));
        assertEquals(1, count("SELECT COUNT(*) FROM Payment WHERE payment_status = 'CONFIRMED' AND payment_method = 'QR' "
                + "AND payment_source = 'AUTOMATIC' AND payment_request_id IS NOT NULL AND obligation_id = ?", obligationId));
        assertEquals(1, count("SELECT COUNT(*) FROM PaymentRequest WHERE status = 'MATCHED' AND matched_at IS NOT NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'PAID'"));
        assertEquals(1, count("SELECT COUNT(*) FROM BankTransaction WHERE processing_status = 'MATCHED' AND payment_id IS NOT NULL"));

        // 4) SePay gửi lại cùng giao dịch: trả 200 (để SePay không gửi tiếp) nhưng không ghi nhận lần hai.
        expect(sepayWebhook(9003, amount, reference), 200);
        // Cùng mã tham chiếu nhưng giao dịch mới sau khi đã thanh toán: không còn yêu cầu PENDING nên không tạo thêm Payment.
        expect(sepayWebhook(9004, amount, reference), 200);
        assertEquals("UNMATCHED", status("9004"));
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

    private int send401WrongKey(int amount) {
        return send("POST", "/integrations/sepay/webhook", "Apikey sai-khoa", body("id", 2, "transferAmount", amount)).status();
    }

    private String status(String externalId) {
        return jdbc.queryForObject("SELECT processing_status FROM BankTransaction WHERE external_transaction_id = ?",
                String.class, externalId);
    }
}
