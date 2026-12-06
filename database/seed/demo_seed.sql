-- ============================================================
-- BlueMoon - dữ liệu demo cho môi trường LOCAL (không dùng cho production).
-- Chạy tự động bởi docker-compose khi volume MySQL còn trống.
-- Tài khoản demo trùng với bộ F01 (AccountDataSeeder): mật khẩu bluemoon26 (công khai, chỉ để chạy thử local).
-- Loại phí (FeeType) do backend tự seed khi khởi động (FeeTypeDataSeeder).
-- Không sửa schema: chỉ INSERT vào các bảng đã có trong BlueMoonV1_schema_revised_3.sql.
-- ============================================================
USE BlueMoonV1;
SET NAMES utf8mb4;

INSERT INTO Person (person_id, full_name, phone) VALUES
    (1, 'Nguyễn Văn BQT', '0900000001'),
    (2, 'Trần Bình NV',    '0900000002'),
    (3, 'Lê Hoa',     '0900000003'),
    (4, 'Phạm Minh',     '0900000004');

INSERT INTO Account (account_id, person_id, username, password_hash, role) VALUES
    (1, 1, 'bqt.nguyenvan', '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'BQT'),
    (2, 2, 'nv.tranbinh',   '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'NV'),
    (3, 3, 'resident.lehoa','$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'RESIDENT'),
    (4, 4, 'resident.phamminh', '$2a$10$.UrkTCipCEZVtAISz/spnuuV6ZD8KPq2q3nRP6VrdYjzobcIBoi8q', 'RESIDENT');

INSERT INTO Apartment (apartment_id, apartment_number, area) VALUES
    (1, 'A-101', 60.00),
    (2, 'A-102', 75.50),
    (3, 'A-201', 90.00);

INSERT INTO Household (household_id, household_name) VALUES
    (1, 'Hộ A-101'),
    (2, 'Hộ A-102');

INSERT INTO HouseholdApartment (household_id, apartment_id, start_date) VALUES
    (1, 1, '2026-01-01'),
    (2, 2, '2026-01-01');

INSERT INTO HouseholdPerson (household_id, person_id, start_date) VALUES
    (1, 3, '2026-01-01'),
    (2, 4, '2026-01-01');
