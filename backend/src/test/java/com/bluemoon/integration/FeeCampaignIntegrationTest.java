package com.bluemoon.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Integration test thực tế với MySQL cho Module F05 (W1-11 & W1-12).
 * Tự động chạy khi bật biến môi trường BLUEMOON_IT_DB_PORT=3306.
 */
@EnabledIfEnvironmentVariable(named = "BLUEMOON_IT_DB_PORT", matches = ".+")
class FeeCampaignIntegrationTest extends IntegrationTestSupport {

    @Test
    void previewCreateUpdateCancelAndDuplicateConstraintAcrossCancelledCampaign() {
        String a101 = expect(post("/apartments", staff, body("apartmentNumber", "A-101", "area", 70.50)), 201)
                .read("$.data.apartmentId");
        // Căn hộ A-102 trống nhưng đang active
        String a102 = expect(post("/apartments", staff, body("apartmentNumber", "A-102", "area", 50.00)), 201)
                .read("$.data.apartmentId");
        // Từ schema r5, khoản thu gắn với hộ gia đình đang ở căn hộ trong kỳ thu: cả hai căn hộ cần có hộ
        createHousehold(a101, 60);
        createHousehold(a102, 60);
        // Căn hộ A-103 bị ngừng hoạt động -> không được tính phí
        String a103 = expect(post("/apartments", staff, body("apartmentNumber", "A-103", "area", 60.00)), 201)
                .read("$.data.apartmentId");
        expect(deactivate(a103), 200);

        String managementFeeId = String.valueOf(count(
                "SELECT fee_type_id FROM FeeType WHERE default_unit_price = 7000.00 LIMIT 1"));

        var req = body(
                "feeTypeId", managementFeeId,
                "campaignName", "Phí quản lý tháng 11/2026",
                "feePeriod", "2026-11",
                "collectionStartDate", "2026-11-01",
                "dueDate", "2026-11-30"
        );

        // 1. Preview không ghi DB, chỉ tính cho A-101 (493500) và A-102 (350000), tổng = 843500
        Response preview = expect(post("/fee-campaigns/preview", staff, req), 200);
        assertEquals(2, preview.<Integer>read("$.data.apartmentCount"));
        assertEquals(843500, preview.<Integer>read("$.data.totalAmount"));
        assertEquals(0, count("SELECT COUNT(*) FROM CollectionCampaign"));
        assertEquals(0, count("SELECT COUNT(*) FROM FeeObligation"));

        // 2. Tạo đợt thu trong transaction
        Response created = expect(post("/fee-campaigns", staff, req), 201);
        String campaignId = created.read("$.data.id");
        assertEquals(2, count("SELECT COUNT(*) FROM FeeObligation WHERE campaign_id = ?", campaignId));
        assertEquals(493500, count("SELECT amount_due FROM FeeObligation WHERE apartment_id = ?", a101));

        // 3. Cấm sửa các trường bất biến; cho phép sửa mô tả/tên
        expectError(call("PATCH", "/fee-campaigns/" + campaignId, staff, body("appliedUnitPrice", 8000)),
                400, "IMMUTABLE_FIELD_UPDATE_FORBIDDEN");
        expect(call("PATCH", "/fee-campaigns/" + campaignId, staff, body("description", "Cập nhật ghi chú")), 200);

        // 4. Chỉ BQT được hủy đợt thu; sau khi hủy vẫn chặn tạo trùng cùng feeType + feePeriod
        expect(post("/fee-campaigns/" + campaignId + "/cancel", staff, body()), 403);
        expect(post("/fee-campaigns/" + campaignId + "/cancel", bqt, body()), 200);
        assertEquals(2, count("SELECT COUNT(*) FROM FeeObligation WHERE payment_status = 'CANCELLED'"));

        expectError(post("/fee-campaigns", bqt, req), 409, "DUPLICATE_FEE_CAMPAIGN");
    }

    @Test
    void residentScopeBlocksOtherApartmentObligations() {
        String own = expect(post("/apartments", staff, body("apartmentNumber", "A-101", "area", 60.00)), 201)
                .read("$.data.apartmentId");
        String other = expect(post("/apartments", staff, body("apartmentNumber", "B-202", "area", 80.00)), 201)
                .read("$.data.apartmentId");
        expect(join(createHousehold(own, 10), "3", 10), 201);

        String feeTypeId = String.valueOf(count("SELECT fee_type_id FROM FeeType LIMIT 1"));
        expect(post("/fee-campaigns", staff, body(
                "feeTypeId", feeTypeId,
                "campaignName", "Phí tháng 12",
                "feePeriod", "2026-12",
                "collectionStartDate", "2026-12-01",
                "dueDate", "2026-12-31"
        )), 201);

        Response residentObs = expect(get("/fee-obligations", resident), 200);
        assertEquals(List.of("A-101"), residentObs.<List<String>>read("$.data.items[*].apartmentNumber"));

        expectError(get("/fee-obligations?apartmentId=" + other, resident), 403, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN");
    }

    @Test
    void donationCampaignCreatesNoFeeObligations() {
        apartment("A-101");
        apartment("A-102");

        Response created = expect(post("/donation-campaigns", staff, body(
                "campaignName", "Quỹ khuyến học chung cư",
                "description", "Đóng góp tự nguyện",
                "startDate", "2026-12-01",
                "endDate", "2026-12-31",
                "targetAmount", 10000000
        )), 201);
        String donationId = created.read("$.data.id");
        assertEquals("DRAFT", created.read("$.data.status"));

        Response activated = expect(post("/donation-campaigns/" + donationId + "/activate", staff, body()), 200);
        assertEquals("ACTIVE", activated.read("$.data.status"));

        // Đảm bảo tuyệt đối không sinh dòng nào trong bảng công nợ FeeObligation
        assertEquals(1, count("SELECT COUNT(*) FROM DonationCampaign WHERE status = 'ACTIVE'"));
        assertEquals(0, count("SELECT COUNT(*) FROM FeeObligation"));
    }
}
