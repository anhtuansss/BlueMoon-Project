package com.bluemoon.integration;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Mọi entity và luồng ghi F05/F06 phải chạy được trên đúng database/BlueMoonV1_schema_revised_5.sql. */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class SchemaMappingIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void everyEntityCanBeSelected() {
        List<String> failures = new ArrayList<>();
        for (EntityType<?> entity : entityManagerFactory.getMetamodel().getEntities()) {
            try (EntityManager em = entityManagerFactory.createEntityManager()) {
                em.createQuery("from " + entity.getName(), entity.getJavaType()).setMaxResults(1).getResultList();
            } catch (RuntimeException e) {
                Throwable cause = e;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                failures.add(entity.getName() + ": " + cause.getMessage());
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void feeCampaignPaymentAndWebhookWriteToCanonicalSchema() {
        String apartmentId = apartment("A-101");
        createHousehold(apartmentId, 60);
        String feeTypeId = String.valueOf(count(
                "SELECT fee_type_id FROM FeeType ORDER BY default_unit_price LIMIT 1"));
        expect(get("/fee-types", staff), 200);
        var campaign = body("feeTypeId", feeTypeId, "campaignName", "Phí tháng 11", "feePeriod", "2026-11",
                "collectionStartDate", "2026-11-01", "dueDate", "2026-11-30");

        expect(post("/fee-campaigns/preview", staff, campaign), 200);
        expect(post("/fee-campaigns", staff, campaign), 201);
        expectError(post("/fee-campaigns", staff, campaign), 409, "DUPLICATE_FEE_CAMPAIGN");
        expect(get("/fee-campaigns", staff), 200);
        expect(get("/fee-obligations?apartmentId=" + apartmentId, staff), 200);
        assertEquals(1, count("SELECT COUNT(*) FROM CollectionCampaign WHERE status = 'ACTIVE' AND created_by = 2"));

        int obligationId = count("SELECT obligation_id FROM FeeObligation");
        int amount = count("SELECT amount_due FROM FeeObligation");
        // paidAt dạng ISO-8601 có "Z" đúng như docs/API_CONTRACT.md
        var payment = body("amount", amount, "method", "CASH", "paidAt", "2026-11-18T07:00:00Z");
        expect(post("/fee-obligations/" + obligationId + "/payments", staff, payment), 201);
        expectError(post("/fee-obligations/" + obligationId + "/payments", staff, payment),
                409, "OBLIGATION_ALREADY_PAID");
        assertEquals(1, count("SELECT COUNT(*) FROM Payment WHERE payment_status = 'CONFIRMED' AND recorded_by = 2"));
        assertEquals(1, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'PAID'"));
        expect(get("/fee-obligations", staff), 200);

        // Webhook thật bắt buộc API key: không có header Authorization thì bị từ chối và không lưu gì.
        expect(post("/integrations/sepay/webhook", null, body("id", 99, "transferAmount", 5000,
                "transferType", "in", "content", "x")), 401);

        // Webhook có API key: nội dung dài 300 ký tự bị cắt còn 255, payload gốc lưu ở raw_payload.
        // Không có mã tham chiếu nên giao dịch được đối soát ngay thành UNMATCHED (không còn nằm ở RECEIVED).
        expect(sepayWebhook(body("id", 1, "accountNumber", SEPAY_TEST_ACCOUNT, "transferType", "in", "transferAmount", 1000,
                "content", "x".repeat(300), "referenceCode", "REF1", "transactionDate", "2026-12-01 10:15:30")), 200);
        assertEquals(1, count("SELECT COUNT(*) FROM BankTransaction WHERE processing_status = 'UNMATCHED' "
                + "AND CHAR_LENGTH(transfer_content) = 255 AND payment_id IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM BankTransaction "
                + "WHERE JSON_UNQUOTE(JSON_EXTRACT(raw_payload, '$.referenceCode')) = 'REF1'"));
    }
}
