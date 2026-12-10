-- ============================================================
-- BlueMoon - dữ liệu demo cho môi trường LOCAL (không dùng cho production).
-- Toàn bộ họ tên, số điện thoại, email (@example.com), CCCD là dữ liệu giả lập, không phải người thật.
-- Chạy tự động bởi docker-compose khi volume MySQL còn trống (sau file schema r5).
-- Tài khoản demo: bqt.khanh (BQT), nv.thuha (NV), cudan.hoang (cư dân căn A-101), mật khẩu chung bluemoon26.
-- Số liệu khớp quy tắc backend: số phải nộp = diện tích x đơn giá (làm tròn HALF_UP), nghĩa vụ PAID có đúng
-- một phiếu thu CONFIRMED bằng số phải nộp. Phiếu QR có PaymentRequest MATCHED và BankTransaction MATCHED.
-- File được sinh bằng script, sửa số liệu thì sửa cả nhóm bảng liên quan.
-- ============================================================
USE BlueMoonV1;
SET NAMES utf8mb4;

-- Người: 2 cán bộ (BQT, NV), 17 cư dân thuộc 7 hộ, 1 người tạm trú
INSERT INTO Person (person_id, full_name, phone, email, identity_number, created_at) VALUES
    (1, 'Trần Quốc Khánh', '0912457386', 'khanh.tranquoc@example.com', '001078004512', '2026-01-05 09:00:00'),
    (2, 'Nguyễn Thị Thu Hà', '0986214573', 'ha.nguyenthithu@example.com', '001189007321', '2026-01-05 09:00:00'),
    (3, 'Lê Minh Hoàng', '0903582417', 'hoang.leminh@example.com', '001085013276', '2026-01-05 09:00:00'),
    (4, 'Phạm Thị Ngọc Anh', '0937415862', 'anh.phamngoc@example.com', '001188020419', '2026-01-05 09:00:00'),
    (5, 'Lê Gia Bảo', NULL, NULL, NULL, '2026-01-05 09:00:00'),
    (6, 'Đỗ Văn Thắng', '0913628045', 'thang.dovan@example.com', '001072006583', '2026-01-05 09:00:00'),
    (7, 'Vũ Thị Lan', '0948153276', NULL, '001175009214', '2026-01-05 09:00:00'),
    (8, 'Đỗ Thùy Linh', '0971836240', 'linh.dothuy@example.com', '001301004867', '2026-01-05 09:00:00'),
    (9, 'Hoàng Đức Mạnh', '0962740518', 'manh.hoangduc@example.com', '001090017352', '2026-01-05 09:00:00'),
    (10, 'Ngô Thị Hương', '0889316207', NULL, '001192011648', '2026-01-05 09:00:00'),
    (11, 'Hoàng Đức Long', '0905267134', NULL, '001095022713', '2026-01-05 09:00:00'),
    (12, 'Bùi Thị Mai', '0918507362', 'mai.buithi@example.com', '001168003195', '2026-01-05 09:00:00'),
    (13, 'Đặng Quang Huy', '0326481597', NULL, '001096018406', '2026-01-05 09:00:00'),
    (14, 'Phan Văn Tùng', '0983261749', 'tung.phanvan@example.com', '001083015827', '2026-01-05 09:00:00'),
    (15, 'Lý Thị Thanh Tâm', '0356702184', NULL, '001186012973', '2026-01-05 09:00:00'),
    (16, 'Phan Minh Khôi', NULL, NULL, NULL, '2026-01-05 09:00:00'),
    (17, 'Vương Thị Hồng Nhung', '0909148625', 'nhung.vuonghong@example.com', '001179008534', '2026-01-05 09:00:00'),
    (18, 'Trịnh Văn Sơn', '0914372086', NULL, '001077010269', '2026-01-05 09:00:00'),
    (19, 'Trịnh Thu Trang', '0868427153', 'trang.trinhthu@example.com', '038304006172', '2026-01-05 09:00:00'),
    (20, 'Đinh Công Thành', '0397215864', 'thanh.dinhcong@example.com', '001093024581', '2026-01-05 09:00:00');

-- Đúng 3 tài khoản demo. must_change_password = FALSE để vào thẳng (tài khoản tạo mới luôn phải đổi mật khẩu).
INSERT INTO Account (account_id, person_id, username, password_hash, role, must_change_password, created_by) VALUES
    (1, 1, 'bqt.khanh', '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'BQT', FALSE, NULL),
    (2, 2, 'nv.thuha', '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'NV', FALSE, 1),
    (3, 3, 'cudan.hoang', '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'RESIDENT', FALSE, 1);

-- 8 căn hộ, B-202 đang trống
INSERT INTO Apartment (apartment_id, apartment_number, area) VALUES
    (1, 'A-101', 65.50),
    (2, 'A-102', 72.00),
    (3, 'A-201', 80.00),
    (4, 'A-202', 95.50),
    (5, 'B-101', 58.00),
    (6, 'B-102', 110.00),
    (7, 'B-201', 76.50),
    (8, 'B-202', 88.00);

INSERT INTO Household (household_id, household_name, contact_phone) VALUES
    (1, 'Hộ Lê Minh Hoàng', '0903582417'),
    (2, 'Hộ Đỗ Văn Thắng', '0913628045'),
    (3, 'Hộ Hoàng Đức Mạnh', '0962740518'),
    (4, 'Hộ Bùi Thị Mai', '0918507362'),
    (5, 'Hộ Phan Văn Tùng', '0983261749'),
    (6, 'Hộ Vương Thị Hồng Nhung', '0909148625'),
    (7, 'Hộ Đinh Công Thành', '0397215864');

INSERT INTO HouseholdApartment (household_id, apartment_id, start_date) VALUES
    (1, 1, '2024-03-01'),
    (2, 2, '2023-08-15'),
    (3, 3, '2025-06-01'),
    (4, 4, '2022-11-20'),
    (5, 5, '2024-09-10'),
    (6, 6, '2025-02-01'),
    (7, 7, '2026-04-15');

-- Hoàng Đức Long đã chuyển đi ngày 15/09/2026 (có bản ghi biến động MOVE_OUT)
INSERT INTO HouseholdPerson (household_id, person_id, start_date, end_date) VALUES
    (1, 3, '2024-03-01', NULL),
    (1, 4, '2024-03-01', NULL),
    (1, 5, '2024-03-01', NULL),
    (2, 6, '2023-08-15', NULL),
    (2, 7, '2023-08-15', NULL),
    (2, 8, '2023-08-15', NULL),
    (3, 9, '2025-06-01', NULL),
    (3, 10, '2025-06-01', NULL),
    (3, 11, '2025-06-01', '2026-09-15'),
    (4, 12, '2022-11-20', NULL),
    (4, 13, '2022-11-20', NULL),
    (5, 14, '2024-09-10', NULL),
    (5, 15, '2024-09-10', NULL),
    (5, 16, '2024-09-10', NULL),
    (6, 17, '2025-02-01', NULL),
    (6, 18, '2025-02-01', NULL),
    (7, 20, '2026-04-15', NULL);

INSERT INTO ResidenceChange (residence_change_id, person_id, apartment_id, change_type, effective_from, effective_to, notes, recorded_by, recorded_at) VALUES
    (1, 3, 1, 'MOVE_IN', '2024-03-01', NULL, 'Gia đình chuyển đến ở theo hợp đồng mua căn hộ.', 2, '2024-03-01 10:00:00'),
    (2, 9, 3, 'MOVE_IN', '2025-06-01', NULL, 'Chuyển đến ở cùng gia đình.', 2, '2025-06-01 09:30:00'),
    (3, 11, 3, 'MOVE_OUT', '2026-09-15', NULL, 'Chuyển đi nơi khác sau khi lập gia đình.', 2, '2026-09-15 15:20:00'),
    (4, 20, 7, 'MOVE_IN', '2026-04-15', NULL, 'Thuê căn hộ, hợp đồng 2 năm.', 2, '2026-04-15 11:00:00'),
    (5, 19, 6, 'TEMPORARY_RESIDENCE', '2026-09-01', '2027-06-30', 'Sinh viên tạm trú cùng gia đình người thân trong năm học.', 2, '2026-09-02 08:40:00'),
    (6, 8, 2, 'TEMPORARY_ABSENCE', '2026-09-05', '2027-01-31', 'Đi công tác nước ngoài.', 2, '2026-09-04 16:10:00');

-- Hai loại phí bắt buộc (backend FeeTypeDataSeeder thấy đã có nên không tạo thêm)
INSERT INTO FeeType (fee_type_id, fee_name, description, default_unit_price, unit) VALUES
    (1, 'Phí dịch vụ', 'Phí dịch vụ chung cư định kỳ tính theo diện tích căn hộ (vệ sinh, bảo vệ, chiếu sáng khu chung)', 2500.00, 'VND/m2/tháng'),
    (2, 'Phí quản lý', 'Phí quản lý vận hành nhà chung cư tính theo diện tích căn hộ', 7000.00, 'VND/m2/tháng');

-- Tháng 10 đã thu đủ và đóng; tháng 11 quá hạn còn nợ (A-202 cả hai khoản, B-201 phí quản lý); tháng 12 đang thu
INSERT INTO CollectionCampaign (campaign_id, fee_type_id, campaign_name, fee_period, applied_unit_price, collection_start_date, due_date, description, status, created_by, created_at) VALUES
    (1, 2, 'Phí quản lý tháng 10/2026', '2026-10', 7000.00, '2026-10-01', '2026-10-31', 'Thu phí quản lý 10/2026 theo diện tích căn hộ, hạn nộp 31/10/2026.', 'CLOSED', 1, '2026-09-28 08:00:00'),
    (2, 1, 'Phí dịch vụ tháng 10/2026', '2026-10', 2500.00, '2026-10-01', '2026-10-31', 'Thu phí dịch vụ 10/2026 theo diện tích căn hộ, hạn nộp 31/10/2026.', 'CLOSED', 1, '2026-09-28 08:00:00'),
    (3, 2, 'Phí quản lý tháng 11/2026', '2026-11', 7000.00, '2026-11-01', '2026-11-30', 'Thu phí quản lý 11/2026 theo diện tích căn hộ, hạn nộp 30/11/2026.', 'ACTIVE', 1, '2026-10-29 08:00:00'),
    (4, 1, 'Phí dịch vụ tháng 11/2026', '2026-11', 2500.00, '2026-11-01', '2026-11-30', 'Thu phí dịch vụ 11/2026 theo diện tích căn hộ, hạn nộp 30/11/2026.', 'ACTIVE', 1, '2026-10-29 08:00:00'),
    (5, 2, 'Phí quản lý tháng 12/2026', '2026-12', 7000.00, '2026-12-01', '2026-12-31', 'Thu phí quản lý 12/2026 theo diện tích căn hộ, hạn nộp 31/12/2026.', 'ACTIVE', 1, '2026-11-28 08:00:00'),
    (6, 1, 'Phí dịch vụ tháng 12/2026', '2026-12', 2500.00, '2026-12-01', '2026-12-31', 'Thu phí dịch vụ 12/2026 theo diện tích căn hộ, hạn nộp 31/12/2026.', 'ACTIVE', 1, '2026-11-28 08:00:00');

INSERT INTO FeeObligation (obligation_id, campaign_id, household_id, apartment_id, area_snapshot, unit_price_snapshot, amount_due, payment_status, created_at) VALUES
    (1, 1, 1, 1, 65.50, 7000.00, 458500, 'PAID', '2026-10-01 08:00:00'),
    (2, 1, 2, 2, 72.00, 7000.00, 504000, 'PAID', '2026-10-01 08:00:00'),
    (3, 1, 3, 3, 80.00, 7000.00, 560000, 'PAID', '2026-10-01 08:00:00'),
    (4, 1, 4, 4, 95.50, 7000.00, 668500, 'PAID', '2026-10-01 08:00:00'),
    (5, 1, 5, 5, 58.00, 7000.00, 406000, 'PAID', '2026-10-01 08:00:00'),
    (6, 1, 6, 6, 110.00, 7000.00, 770000, 'PAID', '2026-10-01 08:00:00'),
    (7, 1, 7, 7, 76.50, 7000.00, 535500, 'PAID', '2026-10-01 08:00:00'),
    (8, 2, 1, 1, 65.50, 2500.00, 163750, 'PAID', '2026-10-01 08:00:00'),
    (9, 2, 2, 2, 72.00, 2500.00, 180000, 'PAID', '2026-10-01 08:00:00'),
    (10, 2, 3, 3, 80.00, 2500.00, 200000, 'PAID', '2026-10-01 08:00:00'),
    (11, 2, 4, 4, 95.50, 2500.00, 238750, 'PAID', '2026-10-01 08:00:00'),
    (12, 2, 5, 5, 58.00, 2500.00, 145000, 'PAID', '2026-10-01 08:00:00'),
    (13, 2, 6, 6, 110.00, 2500.00, 275000, 'PAID', '2026-10-01 08:00:00'),
    (14, 2, 7, 7, 76.50, 2500.00, 191250, 'PAID', '2026-10-01 08:00:00'),
    (15, 3, 1, 1, 65.50, 7000.00, 458500, 'PAID', '2026-11-01 08:00:00'),
    (16, 3, 2, 2, 72.00, 7000.00, 504000, 'PAID', '2026-11-01 08:00:00'),
    (17, 3, 3, 3, 80.00, 7000.00, 560000, 'PAID', '2026-11-01 08:00:00'),
    (18, 3, 4, 4, 95.50, 7000.00, 668500, 'UNPAID', '2026-11-01 08:00:00'),
    (19, 3, 5, 5, 58.00, 7000.00, 406000, 'PAID', '2026-11-01 08:00:00'),
    (20, 3, 6, 6, 110.00, 7000.00, 770000, 'PAID', '2026-11-01 08:00:00'),
    (21, 3, 7, 7, 76.50, 7000.00, 535500, 'UNPAID', '2026-11-01 08:00:00'),
    (22, 4, 1, 1, 65.50, 2500.00, 163750, 'PAID', '2026-11-01 08:00:00'),
    (23, 4, 2, 2, 72.00, 2500.00, 180000, 'PAID', '2026-11-01 08:00:00'),
    (24, 4, 3, 3, 80.00, 2500.00, 200000, 'PAID', '2026-11-01 08:00:00'),
    (25, 4, 4, 4, 95.50, 2500.00, 238750, 'UNPAID', '2026-11-01 08:00:00'),
    (26, 4, 5, 5, 58.00, 2500.00, 145000, 'PAID', '2026-11-01 08:00:00'),
    (27, 4, 6, 6, 110.00, 2500.00, 275000, 'PAID', '2026-11-01 08:00:00'),
    (28, 4, 7, 7, 76.50, 2500.00, 191250, 'PAID', '2026-11-01 08:00:00'),
    (29, 5, 1, 1, 65.50, 7000.00, 458500, 'UNPAID', '2026-12-01 08:00:00'),
    (30, 5, 2, 2, 72.00, 7000.00, 504000, 'PAID', '2026-12-01 08:00:00'),
    (31, 5, 3, 3, 80.00, 7000.00, 560000, 'UNPAID', '2026-12-01 08:00:00'),
    (32, 5, 4, 4, 95.50, 7000.00, 668500, 'UNPAID', '2026-12-01 08:00:00'),
    (33, 5, 5, 5, 58.00, 7000.00, 406000, 'PAID', '2026-12-01 08:00:00'),
    (34, 5, 6, 6, 110.00, 7000.00, 770000, 'PAID', '2026-12-01 08:00:00'),
    (35, 5, 7, 7, 76.50, 7000.00, 535500, 'UNPAID', '2026-12-01 08:00:00'),
    (36, 6, 1, 1, 65.50, 2500.00, 163750, 'UNPAID', '2026-12-01 08:00:00'),
    (37, 6, 2, 2, 72.00, 2500.00, 180000, 'PAID', '2026-12-01 08:00:00'),
    (38, 6, 3, 3, 80.00, 2500.00, 200000, 'UNPAID', '2026-12-01 08:00:00'),
    (39, 6, 4, 4, 95.50, 2500.00, 238750, 'UNPAID', '2026-12-01 08:00:00'),
    (40, 6, 5, 5, 58.00, 2500.00, 145000, 'UNPAID', '2026-12-01 08:00:00'),
    (41, 6, 6, 6, 110.00, 2500.00, 275000, 'PAID', '2026-12-01 08:00:00'),
    (42, 6, 7, 7, 76.50, 2500.00, 191250, 'UNPAID', '2026-12-01 08:00:00');

INSERT INTO DonationCampaign (donation_campaign_id, campaign_name, description, start_date, end_date, target_amount, status, created_by, created_at) VALUES
    (1, 'Quỹ hỗ trợ đồng bào miền Trung khắc phục lũ lụt', 'Quyên góp tự nguyện gửi Ủy ban MTTQ phường để hỗ trợ bà con vùng lũ miền Trung.', '2026-11-05', '2026-12-31', 30000000, 'ACTIVE', 1, '2026-11-04 15:00:00'),
    (2, 'Quỹ khuyến học năm học 2026-2027', 'Trao thưởng cho con em cư dân đạt thành tích tốt trong năm học.', '2026-08-01', '2026-09-15', 15000000, 'CLOSED', 1, '2026-07-28 10:00:00'),
    (3, 'Quỹ trang trí Tết Nguyên đán 2027', 'Trang trí sảnh và khuôn viên tòa nhà dịp Tết.', '2027-01-05', '2027-01-25', 10000000, 'DRAFT', 1, '2026-12-09 16:30:00');

-- Yêu cầu QR đã được SePay đối soát
INSERT INTO PaymentRequest (payment_request_id, apartment_id, obligation_id, donation_campaign_id, amount, payment_reference, status, expires_at, created_by, created_at, matched_at) VALUES
    (1, 1, 15, NULL, 458500, 'BMF15K7Q2MX', 'MATCHED', '2026-11-10 10:29:00', 3, '2026-11-10 09:59:00', '2026-11-10 10:05:00'),
    (2, 1, 22, NULL, 163750, 'BMF22R4TW9P', 'MATCHED', '2026-11-10 10:34:00', 3, '2026-11-10 10:04:00', '2026-11-10 10:10:00'),
    (3, 5, 33, NULL, 406000, 'BMF33H8ZC3N', 'MATCHED', '2026-12-05 14:54:00', 2, '2026-12-05 14:24:00', '2026-12-05 14:30:00');

-- Phiếu thu: tiền mặt/chuyển khoản do NV ghi nhận, QR tự động, một phiếu bị BQT hủy, và các khoản đóng góp
INSERT INTO Payment (payment_id, obligation_id, donation_campaign_id, apartment_id, payment_request_id, payer_person_id, amount, payment_method, payment_source, payment_status, recorded_by, paid_at, reversed_by, reversed_at, reversal_reason, created_at) VALUES
    (1, 1, NULL, 1, NULL, 3, 458500, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-06 10:15:00', NULL, NULL, NULL, '2026-10-06 10:15:00'),
    (2, 2, NULL, 2, NULL, 6, 504000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-08 11:15:00', NULL, NULL, NULL, '2026-10-08 11:15:00'),
    (3, 3, NULL, 3, NULL, 9, 560000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-12 12:15:00', NULL, NULL, NULL, '2026-10-12 12:15:00'),
    (4, 4, NULL, 4, NULL, 12, 668500, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-15 13:15:00', NULL, NULL, NULL, '2026-10-15 13:15:00'),
    (5, 5, NULL, 5, NULL, 14, 406000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-09 14:15:00', NULL, NULL, NULL, '2026-10-09 14:15:00'),
    (6, 6, NULL, 6, NULL, 17, 770000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-20 15:15:00', NULL, NULL, NULL, '2026-10-20 15:15:00'),
    (7, 7, NULL, 7, NULL, 20, 535500, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-25 16:15:00', NULL, NULL, NULL, '2026-10-25 16:15:00'),
    (8, 8, NULL, 1, NULL, 3, 163750, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-06 10:20:00', NULL, NULL, NULL, '2026-10-06 10:20:00'),
    (9, 9, NULL, 2, NULL, 6, 180000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-08 11:20:00', NULL, NULL, NULL, '2026-10-08 11:20:00'),
    (10, 10, NULL, 3, NULL, 9, 200000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-12 12:20:00', NULL, NULL, NULL, '2026-10-12 12:20:00'),
    (11, 11, NULL, 4, NULL, 12, 238750, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-15 13:20:00', NULL, NULL, NULL, '2026-10-15 13:20:00'),
    (12, 12, NULL, 5, NULL, 14, 145000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-09 14:20:00', NULL, NULL, NULL, '2026-10-09 14:20:00'),
    (13, 13, NULL, 6, NULL, 17, 275000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-10-20 15:20:00', NULL, NULL, NULL, '2026-10-20 15:20:00'),
    (14, 14, NULL, 7, NULL, 20, 191250, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-10-25 16:20:00', NULL, NULL, NULL, '2026-10-25 16:20:00'),
    (15, 15, NULL, 1, 1, NULL, 458500, 'QR', 'AUTOMATIC', 'CONFIRMED', NULL, '2026-11-10 10:05:00', NULL, NULL, NULL, '2026-11-10 10:05:00'),
    (16, 16, NULL, 2, NULL, 6, 504000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-07 11:05:00', NULL, NULL, NULL, '2026-11-07 11:05:00'),
    (17, 17, NULL, 3, NULL, 9, 560000, 'CASH', 'MANUAL', 'REVERSED', 2, '2026-11-12 16:20:00', 1, '2026-11-12 17:05:00', 'Nhân viên ghi nhầm vào căn hộ A-201, tiền mặt là của căn hộ khác. Đã thu lại đúng hộ.', '2026-11-12 16:20:00'),
    (18, 17, NULL, 3, NULL, 9, 560000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-13 12:05:00', NULL, NULL, NULL, '2026-11-13 12:05:00'),
    (19, 19, NULL, 5, NULL, 14, 406000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-11-18 14:05:00', NULL, NULL, NULL, '2026-11-18 14:05:00'),
    (20, 20, NULL, 6, NULL, 17, 770000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-22 15:05:00', NULL, NULL, NULL, '2026-11-22 15:05:00'),
    (21, 22, NULL, 1, 2, NULL, 163750, 'QR', 'AUTOMATIC', 'CONFIRMED', NULL, '2026-11-10 10:10:00', NULL, NULL, NULL, '2026-11-10 10:10:00'),
    (22, 23, NULL, 2, NULL, 6, 180000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-07 11:10:00', NULL, NULL, NULL, '2026-11-07 11:10:00'),
    (23, 24, NULL, 3, NULL, 9, 200000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-13 12:10:00', NULL, NULL, NULL, '2026-11-13 12:10:00'),
    (24, 26, NULL, 5, NULL, 14, 145000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-11-18 14:10:00', NULL, NULL, NULL, '2026-11-18 14:10:00'),
    (25, 27, NULL, 6, NULL, 17, 275000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-22 15:10:00', NULL, NULL, NULL, '2026-11-22 15:10:00'),
    (26, 28, NULL, 7, NULL, 20, 191250, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-11-27 18:40:00', NULL, NULL, NULL, '2026-11-27 18:40:00'),
    (27, 30, NULL, 2, NULL, 6, 504000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-12-03 11:30:00', NULL, NULL, NULL, '2026-12-03 11:30:00'),
    (28, 33, NULL, 5, 3, NULL, 406000, 'QR', 'AUTOMATIC', 'CONFIRMED', NULL, '2026-12-05 14:30:00', NULL, NULL, NULL, '2026-12-05 14:30:00'),
    (29, 34, NULL, 6, NULL, 17, 770000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-12-08 15:30:00', NULL, NULL, NULL, '2026-12-08 15:30:00'),
    (30, 37, NULL, 2, NULL, 6, 180000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-12-03 11:35:00', NULL, NULL, NULL, '2026-12-03 11:35:00'),
    (31, 41, NULL, 6, NULL, 17, 275000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-12-08 15:35:00', NULL, NULL, NULL, '2026-12-08 15:35:00'),
    (32, NULL, 1, 1, NULL, 3, 500000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-11-08 19:10:00', NULL, NULL, NULL, '2026-11-08 19:10:00'),
    (33, NULL, 1, 2, NULL, 6, 1000000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-09 08:45:00', NULL, NULL, NULL, '2026-11-09 08:45:00'),
    (34, NULL, 1, 5, NULL, 14, 300000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-11-15 18:20:00', NULL, NULL, NULL, '2026-11-15 18:20:00'),
    (35, NULL, 1, 6, NULL, 17, 2000000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-11-21 10:05:00', NULL, NULL, NULL, '2026-11-21 10:05:00'),
    (36, NULL, 1, 4, NULL, 12, 500000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-12-02 17:40:00', NULL, NULL, NULL, '2026-12-02 17:40:00'),
    (37, NULL, 2, 1, NULL, 3, 300000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-08-05 19:00:00', NULL, NULL, NULL, '2026-08-05 19:00:00'),
    (38, NULL, 2, 2, NULL, 6, 200000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-08-06 18:30:00', NULL, NULL, NULL, '2026-08-06 18:30:00'),
    (39, NULL, 2, 3, NULL, 9, 500000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-08-12 09:15:00', NULL, NULL, NULL, '2026-08-12 09:15:00'),
    (40, NULL, 2, 4, NULL, 12, 1000000, 'CASH', 'MANUAL', 'CONFIRMED', 2, '2026-08-20 17:50:00', NULL, NULL, NULL, '2026-08-20 17:50:00'),
    (41, NULL, 2, 5, NULL, 14, 500000, 'BANK_TRANSFER', 'MANUAL', 'CONFIRMED', 2, '2026-09-02 08:30:00', NULL, NULL, NULL, '2026-09-02 08:30:00');

-- Giao dịch ngân hàng từ SePay (số tài khoản nhận là số giả)
INSERT INTO BankTransaction (bank_transaction_id, external_transaction_id, receiving_account_number, direction, amount, transfer_content, transaction_at, received_at, processing_status, payment_id, raw_payload, processing_note) VALUES
    (1, '48213137', '0123456789', 'IN', 458500, 'BMF15K7Q2MX chuyen tien phi can ho A-101', '2026-11-10 10:05:00', '2026-11-10 10:06:00', 'MATCHED', 15, '{"id": 48213137, "gateway": "MBBank", "transactionDate": "2026-11-10 10:05:00", "accountNumber": "0123456789", "code": null, "content": "BMF15K7Q2MX chuyen tien phi can ho A-101", "transferType": "in", "transferAmount": 458500, "accumulated": null, "subAccount": null, "referenceCode": "FT2648213137", "description": "BMF15K7Q2MX chuyen tien phi can ho A-101"}', 'Đối soát tự động thành công (BMF15K7Q2MX)'),
    (2, '48213274', '0123456789', 'IN', 163750, 'BMF22R4TW9P chuyen tien phi can ho A-101', '2026-11-10 10:10:00', '2026-11-10 10:11:00', 'MATCHED', 21, '{"id": 48213274, "gateway": "MBBank", "transactionDate": "2026-11-10 10:10:00", "accountNumber": "0123456789", "code": null, "content": "BMF22R4TW9P chuyen tien phi can ho A-101", "transferType": "in", "transferAmount": 163750, "accumulated": null, "subAccount": null, "referenceCode": "FT2648213274", "description": "BMF22R4TW9P chuyen tien phi can ho A-101"}', 'Đối soát tự động thành công (BMF22R4TW9P)'),
    (3, '48213411', '0123456789', 'IN', 406000, 'BMF33H8ZC3N chuyen tien phi can ho B-101', '2026-12-05 14:30:00', '2026-12-05 14:31:00', 'MATCHED', 28, '{"id": 48213411, "gateway": "MBBank", "transactionDate": "2026-12-05 14:30:00", "accountNumber": "0123456789", "code": null, "content": "BMF33H8ZC3N chuyen tien phi can ho B-101", "transferType": "in", "transferAmount": 406000, "accumulated": null, "subAccount": null, "referenceCode": "FT2648213411", "description": "BMF33H8ZC3N chuyen tien phi can ho B-101"}', 'Đối soát tự động thành công (BMF33H8ZC3N)'),
    (4, '48213622', '0123456789', 'IN', 500000, 'CK TIEN PHI THANG 12 CAN HO A202', '2026-12-09 19:42:10', '2026-12-09 19:42:12', 'UNMATCHED', NULL, '{"id": 48213622, "gateway": "MBBank", "transactionDate": "2026-12-09 19:42:10", "accountNumber": "0123456789", "code": null, "content": "CK TIEN PHI THANG 12 CAN HO A202", "transferType": "in", "transferAmount": 500000, "accumulated": null, "subAccount": null, "referenceCode": "FT2648213622", "description": "CK TIEN PHI THANG 12 CAN HO A202"}', 'Không tìm thấy mã tham chiếu thanh toán đang chờ trong nội dung chuyển khoản');

INSERT INTO NotificationSetting (setting_key, days_before_due, first_reminder_after_due, reminder_interval, max_reminders, is_enabled, updated_by) VALUES
    ('GLOBAL', 3, 1, 3, 3, TRUE, 1);

INSERT INTO Complaint (complaint_id, created_by_account_id, title, content, status, response_content, responded_by, responded_at, created_at) VALUES
    (1, 3, 'Thang máy tòa A dừng đột ngột giữa các tầng', 'Tối 17/11 thang máy số 2 tòa A dừng giữa tầng 1 và tầng 2 khoảng 5 phút. Đề nghị ban quản lý kiểm tra lại.', 'RESOLVED', 'Ban quản lý đã mời đơn vị bảo trì kiểm tra và thay cảm biến cửa thang số 2 ngày 19/11. Thang đã hoạt động bình thường.', 2, '2026-11-20 14:00:00', '2026-11-18 07:45:00'),
    (2, 3, 'Đèn hành lang tầng 1 tòa A bị hỏng', 'Hai bóng đèn gần cửa căn hộ A-101 và A-102 không sáng từ đầu tháng 12, buổi tối đi lại rất tối.', 'IN_PROGRESS', NULL, NULL, NULL, '2026-12-03 20:10:00'),
    (3, 3, 'Tiếng ồn sau 22 giờ từ căn hộ tầng trên', 'Nhiều tối gần đây có tiếng kéo đồ đạc sau 22 giờ, mong ban quản lý nhắc nhở giúp.', 'NEW', NULL, NULL, NULL, '2026-12-09 22:35:00');

-- Thông báo của tài khoản cư dân (đã đọc và chưa đọc)
INSERT INTO Notification (notification_id, account_id, obligation_id, complaint_id, created_by, title, content, notification_type, sent_at, read_at) VALUES
    (1, 3, NULL, NULL, 1, 'Thông báo họp cư dân cuối năm 2026', 'Ban quản trị tổ chức họp cư dân lúc 19 giờ 30 ngày 20/12/2026 tại sảnh tầng 1 tòa A. Nội dung: báo cáo thu chi năm 2026 và kế hoạch bảo trì năm 2027.', 'ANNOUNCEMENT', '2026-12-01 09:00:00', '2026-12-01 20:15:00'),
    (2, 3, NULL, NULL, 2, 'Lịch cắt nước bảo trì bể chứa ngày 14/12/2026', 'Tòa nhà tạm ngừng cấp nước từ 8 giờ đến 12 giờ ngày 14/12/2026 để vệ sinh bể chứa. Cư dân vui lòng chủ động trữ nước.', 'ANNOUNCEMENT', '2026-12-08 10:30:00', NULL),
    (3, 3, 15, NULL, NULL, 'Đã nhận thanh toán Phí quản lý tháng 11/2026', 'Hệ thống đã nhận 458.500 đ cho căn hộ A-101 qua mã QR. Cảm ơn gia đình đã nộp phí đúng hạn.', 'PAYMENT_CONFIRMED', '2026-11-10 10:06:00', '2026-11-10 12:30:00'),
    (4, 3, NULL, 1, 2, 'Phản hồi khiếu nại: Thang máy tòa A dừng đột ngột giữa các tầng', 'Ban quản lý đã mời đơn vị bảo trì kiểm tra và thay cảm biến cửa thang số 2 ngày 19/11. Thang đã hoạt động bình thường.', 'COMPLAINT_RESPONSE', '2026-11-20 14:00:00', '2026-11-20 18:20:00'),
    (5, 3, NULL, NULL, NULL, 'Cảm ơn gia đình đã ủng hộ Quỹ hỗ trợ đồng bào miền Trung', 'Ban quản trị đã nhận 500.000 đ ủng hộ của căn hộ A-101. Xin chân thành cảm ơn.', 'DONATION_RECEIVED', '2026-11-08 19:15:00', '2026-11-09 07:00:00'),
    (6, 3, 29, NULL, NULL, 'Nhắc nộp phí căn hộ A-101: Phí quản lý tháng 12/2026', 'Khoản Phí quản lý tháng 12/2026 của căn hộ A-101 là 458.500 đ. sắp đến hạn nộp ngày 31/12/2026.', 'FEE_REMINDER', '2026-12-09 08:00:00', NULL);
