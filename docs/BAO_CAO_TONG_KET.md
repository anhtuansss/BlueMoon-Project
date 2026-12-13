# BÁO CÁO TỔNG KẾT DỰ ÁN BLUEMOON — QUẢN LÝ CHUNG CƯ

Ngày: 10/12/2026 · Phiên bản CSDL: `BlueMoonV1_schema_revised_5`

## 1. Tổng quan

BlueMoon là hệ thống quản lý chung cư gồm: Backend Spring Boot 4 (Java 21, JPA/Hibernate, Spring Security + JWT), Frontend React + Vite + Tailwind, CSDL MySQL 8 (Docker, mặc định cổng 3306).
Ba vai trò: **BQT** (Ban quản trị), **NV** (Nhân viên), **Cư dân (RESIDENT)**.

## 2. Các chức năng đã hoàn thành

### 2.1 Xác thực và tài khoản
- Đăng nhập JWT, phân quyền theo vai trò ở cả backend và giao diện.
- BQT tạo, sửa, đổi trạng thái và đổi vai trò tài khoản. NV chỉ được tạo tài khoản cư dân (tạo BQT/NV bị từ chối 403).
- Đăng xuất thu hồi token; tùy chọn "Ghi nhớ đăng nhập" (lưu phiên lâu dài hay chỉ trong phiên trình duyệt).
- **Cư dân tự đổi mật khẩu.** Tài khoản mới có `must_change_password = TRUE` nên bị buộc đổi mật khẩu ở lần đăng nhập đầu.
- **Quên mật khẩu bằng OTP qua email:** OTP 6 số, băm bằng BCrypt, hiệu lực 10 phút, dùng một lần, tối đa 5 lần nhập sai, yêu cầu mới thì vô hiệu mã cũ. Phản hồi luôn giống nhau dù tên đăng nhập có tồn tại hay không, nên không lộ thông tin tài khoản.
- BQT và NV **không** đặt lại mật khẩu của người khác (theo schema r5).

### 2.2 Cư dân, hộ gia đình, căn hộ
- Quản lý căn hộ, nhân khẩu, hộ gia đình và lịch sử cư trú (`HouseholdApartment` theo ngày bắt đầu/kết thúc).
- Tra cứu căn hộ và hộ đang cư trú.

### 2.3 Phí bắt buộc theo hộ gia đình (r5)
- Đợt thu: xem trước (không ghi DB), tạo (có hiệu lực ngay, trạng thái ACTIVE, sinh khoản thu cho từng hộ), sửa, hủy (chỉ BQT). Không tạo được hai đợt cùng loại phí và kỳ.
- Khoản thu `FeeObligation` gắn với `household_id`: hộ đã cư trú trong căn hộ ở kỳ thu, xác định bằng điều kiện `start_date <= cuối kỳ AND (end_date IS NULL OR end_date >= đầu kỳ)`.
- Căn hộ chưa có hộ trong kỳ thì bị bỏ qua khi tạo đợt thu.
- Trạng thái quá hạn (OVERDUE) được tính từ hạn nộp, không lưu trong DB.
- Cư dân chỉ thấy khoản thu và đợt thu của hộ mình.

### 2.4 Thanh toán
- Thu phí thủ công và tra cứu phiếu thu.
- Sinh mã **VietQR** và đối soát giao dịch tự động qua webhook SePay. Giao dịch sai số tiền, sai tài khoản hoặc QR hết hạn được đánh dấu "Không hợp lệ" (`INVALID`), không có mã tham chiếu là `UNMATCHED`; BQT/NV xử lý tay các giao dịch này. SePay gửi lại cùng giao dịch thì chỉ ghi nhận một lần.
- Khoản thu bắt buộc nộp một lần đủ số tiền. Chỉ BQT được hủy phiếu thu; công nợ quay lại chưa nộp.

### 2.5 Đóng góp tự nguyện
- Tạo đợt đóng góp, ghi nhận đóng góp, mã QR cho đóng góp.

### 2.6 Thông báo và khiếu nại
- Thông báo từ ban quản lý, và thông báo phản hồi khiếu nại tới người gửi. Có huy hiệu số thông báo chưa đọc.
- **Nhắc phí tự động** theo lịch (08:00 hằng ngày); BQT cấu hình khoảng cách và số lần nhắc. NV/BQT cũng có thể gửi nhắc phí thủ công.
- Cư dân gửi khiếu nại, nhân viên xử lý và phản hồi.
- Thông báo và phản hồi khiếu nại chỉ hiển thị trong ứng dụng, không gửi email (đúng phạm vi SRS). Email chỉ dùng để gửi OTP quên mật khẩu.

### 2.7 Dashboard và Báo cáo
- Dashboard tổng quan, báo cáo thống kê thu phí và đóng góp.
- **Xuất báo cáo thu phí ra Excel (.xlsx) và PDF** (BQT/NV; cư dân bị từ chối). PDF dùng font DejaVu nhúng để hiển thị đúng tiếng Việt.

## 3. Cơ sở dữ liệu
- Schema r5 nằm trong thư mục `database/`.
- Script nâng cấp `database/migrations/r3_to_r5.sql` dành cho DB đang dùng r3.
- Seed demo `database/seed/demo_seed.sql`.

## 4. Kiểm thử
- Backend: **229 test (54 tích hợp), 0 lỗi**: 149 unit test, 26 test tầng web/bảo mật (RBAC), 54 test tích hợp với MySQL thật. Test tích hợp tự bỏ qua khi chưa đặt biến `BLUEMOON_IT_DB_PORT`.
- Frontend: `npm run build` thành công.
- Đã thử qua API: luồng OTP (đúng, sai, dùng lại), ép đổi mật khẩu, loại bỏ API đặt lại mật khẩu của nhân viên (trả 404), xem trước đợt thu theo hộ.

## 5. Hạn chế đã biết và hướng phát triển
| # | Nội dung | Ghi chú |
|---|----------|---------|
| 1 | Môi trường dev dùng Mailpit (chạy cùng `docker compose`, xem thư OTP ở http://localhost:8025); chưa thử với máy chủ email thật. Không cấu hình SMTP thì OTP được ghi vào log backend (`[DEV]`). | Triển khai thật cần `MAIL_*` và `APP_MAIL_LOG_OTP=false`. |
| 2 | Lịch sử thanh toán của cư dân và báo cáo phía quản trị vẫn lọc theo căn hộ, chưa theo hộ. | Cần chuyển sang `household_id`. |
| 3 | Màn Quên mật khẩu và hộp thoại ép đổi mật khẩu mới được kiểm thử bằng API, chưa có kiểm thử giao diện tự động. | |
| 4 | Chưa có kiểm thử giao diện (E2E) tự động. | |
| 5 | BQT/NV chưa có chức năng đặt lại mật khẩu cho cư dân; cư dân tự đặt lại bằng OTP. | `docs/SRS.md` F01 ghi BQT/NV được đặt lại mật khẩu cư dân; hiện chỉ có tự đổi mật khẩu và OTP qua email. |
| 6 | Thông báo chỉ hiển thị trong ứng dụng, chưa gửi email (cột `emailed_at` chưa dùng). | Email hiện chỉ dùng để gửi OTP quên mật khẩu. |

## 6. Hướng dẫn chạy
1. Ở thư mục gốc: `copy .env.example .env`, đặt `MYSQL_ROOT_PASSWORD`, rồi `docker compose up -d` (MySQL cổng 3306; lần đầu tự nạp schema r5 và seed demo).
2. Backend: `cd backend && ./mvnw spring-boot:run` (cần biến `DB_PORT`, `DB_PASSWORD`, `DB_NAME`), chạy ở cổng 8080.
3. Frontend: `cd frontend && npm install && npm run dev`, chạy ở cổng 5173.
4. Tài khoản demo: `bqt.khanh` (BQT), `nv.thuha` (NV), `cudan.hoang` (cư dân A-101), mật khẩu `bluemoon26`.
