-- Nâng database đã tạo từ schema revised_3 lên revised_5, giữ nguyên dữ liệu.
-- Chạy một lần trên database cục bộ: mysql -u root -p BlueMoonV1 < database/migrations/r3_to_r5.sql
-- Database mới tạo từ BlueMoonV1_schema_revised_5.sql thì KHÔNG cần file này.
USE BlueMoonV1;
SET NAMES utf8mb4;

-- Account: buộc đổi mật khẩu ở lần đăng nhập đầu. Tài khoản đang dùng được coi là đã đổi.
ALTER TABLE Account
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT TRUE AFTER is_active;
UPDATE Account SET must_change_password = FALSE;

CREATE TABLE IF NOT EXISTS PasswordResetToken (
    token_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    account_id BIGINT UNSIGNED NOT NULL,
    otp_hash VARCHAR(255) NOT NULL,
    expires_at DATETIME NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    used_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (token_id),
    KEY idx_password_reset_account_created (account_id, created_at),
    CONSTRAINT chk_password_reset_attempts CHECK (attempt_count >= 0),
    CONSTRAINT chk_password_reset_expiry CHECK (expires_at > created_at),
    CONSTRAINT fk_password_reset_account
        FOREIGN KEY (account_id) REFERENCES Account (account_id)
        ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB;

-- FeeObligation: gắn hộ gia đình. Lấy hộ có thời gian ở căn hộ gần nhất; căn hộ chưa từng có hộ
-- (dữ liệu thử) được gán một hộ ghi nhận lại để không mất công nợ.
INSERT INTO Household (household_name, is_active)
SELECT CONCAT('Hộ ', a.apartment_number, ' (ghi nhận lại)'), FALSE
FROM Apartment a
WHERE a.apartment_id IN (SELECT DISTINCT apartment_id FROM FeeObligation)
  AND NOT EXISTS (SELECT 1 FROM HouseholdApartment ha WHERE ha.apartment_id = a.apartment_id);

INSERT INTO HouseholdApartment (household_id, apartment_id, start_date, end_date)
SELECT h.household_id, a.apartment_id, DATE(a.created_at), DATE(a.created_at)
FROM Apartment a
JOIN Household h ON h.household_name = CONCAT('Hộ ', a.apartment_number, ' (ghi nhận lại)')
WHERE NOT EXISTS (SELECT 1 FROM HouseholdApartment ha WHERE ha.apartment_id = a.apartment_id);

ALTER TABLE FeeObligation ADD COLUMN household_id BIGINT UNSIGNED NULL AFTER campaign_id;
UPDATE FeeObligation fo
SET household_id = (SELECT ha.household_id FROM HouseholdApartment ha
                    WHERE ha.apartment_id = fo.apartment_id
                    ORDER BY ha.start_date DESC, ha.assignment_id DESC LIMIT 1);
ALTER TABLE FeeObligation
    MODIFY household_id BIGINT UNSIGNED NOT NULL,
    ADD KEY idx_obligation_household (household_id),
    ADD CONSTRAINT fk_obligation_household
        FOREIGN KEY (household_id) REFERENCES Household (household_id)
        ON DELETE RESTRICT ON UPDATE CASCADE;

-- OVERDUE không còn lưu: suy ra từ hạn nộp qua view v_fee_obligation.
UPDATE FeeObligation SET payment_status = 'UNPAID' WHERE payment_status = 'OVERDUE';
ALTER TABLE FeeObligation
    MODIFY payment_status ENUM('UNPAID', 'PAID', 'CANCELLED') NOT NULL DEFAULT 'UNPAID'
    COMMENT 'OVERDUE is derived: see view v_fee_obligation';

CREATE OR REPLACE VIEW v_fee_obligation AS
SELECT fo.obligation_id, fo.campaign_id, fo.household_id, fo.apartment_id,
       fo.area_snapshot, fo.unit_price_snapshot, fo.amount_due, fo.payment_status,
       c.fee_type_id, c.fee_period, c.due_date,
       CASE WHEN fo.payment_status = 'UNPAID' AND c.due_date < CURDATE()
            THEN 'OVERDUE' ELSE fo.payment_status END AS effective_status
FROM FeeObligation fo
JOIN CollectionCampaign c ON c.campaign_id = fo.campaign_id;

-- Notification: loại mới, người soạn, khiếu nại liên quan, thời điểm gửi email.
ALTER TABLE Notification
    ADD COLUMN complaint_id BIGINT UNSIGNED NULL AFTER obligation_id,
    ADD COLUMN created_by BIGINT UNSIGNED NULL AFTER complaint_id,
    MODIFY notification_type ENUM('FEE_REMINDER','PAYMENT_CONFIRMED','PAYMENT_FAILED','DONATION_RECEIVED',
                                  'ANNOUNCEMENT','COMPLAINT_RESPONSE','SYSTEM') NOT NULL,
    ADD COLUMN emailed_at DATETIME NULL AFTER sent_at,
    ADD KEY idx_notification_complaint (complaint_id),
    ADD KEY idx_notification_created_by (created_by),
    ADD CONSTRAINT fk_notification_created_by
        FOREIGN KEY (created_by) REFERENCES Account (account_id) ON DELETE SET NULL ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_notification_complaint
        FOREIGN KEY (complaint_id) REFERENCES Complaint (complaint_id) ON DELETE SET NULL ON UPDATE RESTRICT;

-- Revision 5 bỏ luồng cư dân gửi yêu cầu thay đổi (BQT/NV tự ghi nhận). Bảng cũ đang rỗng.
DROP TABLE IF EXISTS ResidentChangeRequest;
