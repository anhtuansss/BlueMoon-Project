# BlueMoon — Phân công giai đoạn tiếp theo

> Audit ngày 2026-12-07 trên `main` (commit 08ace57 = `origin/main`).
> Test backend: 171 test, 0 fail, 13 lỗi do MySQL chưa bật (các test tích hợp DB chưa kiểm chứng).
> Frontend chưa có test, chưa chạy build/lint trong lần audit này.

## 0. Quy tắc chung (đọc trước khi làm, kể cả khi dùng AI)

- Stack: Spring Boot (Maven, `backend/`), React + Vite (`frontend/`), MySQL. Schema chuẩn: `database/BlueMoonV1_schema_revised_3.sql`, seed demo: `database/seed/demo_seed.sql`.
- Làm việc trên nhánh tạo từ `main` mới nhất (`git pull` trước). Không làm trên `feature/payment` cũ. Không push thẳng `main`, tạo PR.
- API prefix `/api/v1`. Role: `BQT` (ban quản trị), `NV` (nhân viên), `CU_DAN` (cư dân). Mọi endpoint mới phải có phân quyền rõ ràng và test RBAC (xem `SecurityRbacTest`).
- Backend theo mẫu hiện có: `controller` → `service` (interface) → `service/impl` → `repository`, DTO trong `dto/<module>`, lỗi qua `AppException` và `GlobalExceptionHandler`. Entity phải khớp đúng bảng trong schema (không đổi schema nếu chưa báo cả nhóm).
- Frontend: gọi API qua `frontend/src/services/*` (xem `apiClient.js`, `paymentService.js` làm mẫu). Không dùng `data/mock.js` cho phần đã có API. Dùng component trong `components/ui`.
- Mỗi task xong phải có: test backend (unit/web test, test tích hợp nếu đụng DB), build frontend không lỗi, tự chạy thử trên trình duyệt theo role liên quan.
- Cập nhật `docs/API_CONTRACT.md` khi thêm/đổi endpoint.
- Bật MySQL bằng Docker (xem README và `application.properties`) trước khi chạy test tích hợp.

## 1. Tiến độ hiện tại

| Module | Phụ trách | Trạng thái | Còn thiếu |
|---|---|---|---|
| F01 Tài khoản & phân quyền | Nguyên | Một phần | Có login/logout/`/me`, JWT blacklist, test RBAC. Thiếu API + UI quản lý tài khoản (`AccountService` chỉ dùng cho seeder, không có controller). `LoginPage` còn TODO redirect theo role |
| F02 Căn hộ | Thành | Xong code, test DB chưa kiểm chứng | Chạy lại test tích hợp với MySQL |
| F03 Hộ gia đình & cư dân | Thành | Xong code, test DB chưa kiểm chứng | Như trên |
| F04 Biến động cư trú | Thành | Xong code, test DB chưa kiểm chứng | Như trên |
| F05 Khoản thu & đóng góp | Long | Một phần | Backend đủ. `FeesPage` còn mock, chưa nối API |
| F06 Thu tiền & QR (SePay) | Tuấn | Xong code, QA lại một phần | Test tích hợp thanh toán đang lỗi do MySQL; QA lại QR/tiền mặt/đảo phiếu; webhook SePay thật chưa test (mới có mock) |
| F07 Tra cứu & thống kê | Long | Một phần | Mới có `FinancialSummaryCalculator`. Chưa có API thống kê/tra cứu; `DashboardPage`, `ReportsPage` còn mock |
| F08 Thông báo | Nguyên | Chưa làm | Bảng `Notification`, `NotificationSetting` có trong schema; chưa có entity/API/UI; `NoticesPage` mock |
| F09 Khiếu nại | Tuấn | Chưa làm | Bảng `Complaint` có trong schema; chưa có entity/API/UI; `IssuesPage` mock |

## 2. Phân công

### Nguyên — F01, F08

| # | Task | Ưu tiên | Bàn giao |
|---|---|---|---|
| N1 | API quản lý tài khoản (tạo, khóa/mở, reset/đổi mật khẩu, gán role) + màn hình quản trị (chỉ BQT) | MUST | Controller + UI + test RBAC |
| N2 | `LoginPage`: redirect theo role (BQT/NV → `/dashboard`, CU_DAN → trang cư dân), ghi nhớ phiên | MUST | Đăng nhập đúng cho 3 role |
| N3 | F08: entity, repository, service, API (BQT/NV gửi thông báo, cư dân xem, đánh dấu đã đọc, cài đặt nhận thông báo) | MUST | API + test |
| N4 | Nối `NoticesPage` vào API F08 | MUST | Trang hết mock, hiển thị theo role |

### Thành — F02, F03, F04 (+ hỗ trợ UI F07)

| # | Task | Ưu tiên | Bàn giao |
|---|---|---|---|
| T1 | Bật MySQL, chạy lại toàn bộ test tích hợp F02–F04 (`ApartmentIntegrationTest`, `ResidentHouseholdIntegrationTest`, `ResidenceChange*`, `ResidenceFixIntegrationTest`, `SchemaMappingIntegrationTest`), sửa lỗi | MUST | Kết quả pass/fail |
| T2 | Browser QA F02–F04 theo từng role: phân quyền, validation, luồng cư trú | MUST | Danh sách lỗi đã sửa |
| T3 | UI `DashboardPage`, `ReportsPage` theo API F07 của Long | SHOULD | Hiển thị dữ liệu thật. Long vẫn là chủ F07 |

Phụ thuộc: T3 chờ Long chốt hợp đồng API F07 (L2).

### Long — F05, F07

| # | Task | Ưu tiên | Bàn giao |
|---|---|---|---|
| L1 | Nối `FeesPage` vào API: danh sách, preview, tạo, hủy campaign; tạo/kích hoạt/đóng donation | MUST | Trang hết mock, có xác nhận và báo lỗi |
| L2 | Chốt sớm hợp đồng API F07 (ghi vào `docs/API_CONTRACT.md`), rồi làm API thống kê thu/nợ theo kỳ, căn hộ, khoản thu + tra cứu có filter | MUST | Endpoint + test |
| L3 | Test tích hợp F05 trên MySQL | SHOULD | Test pass |

### Tuấn — F06, F09

| # | Task | Ưu tiên | Bàn giao |
|---|---|---|---|
| U1 | F09: entity, repository, service, API (cư dân gửi khiếu nại, BQT/NV tiếp nhận, phản hồi, đổi trạng thái) | MUST | API + test |
| U2 | `IssuesPage` cho cả cư dân và BQT/NV | MUST | Luồng khiếu nại chạy thật |
| U3 | Sửa lỗi test thanh toán F06 khi chạy với MySQL (`MockPaymentFlowIntegrationTest`, `SchemaMappingIntegrationTest`) | MUST | Test pass |
| U4 | Browser QA lại F06: QR, tiền mặt, đảo phiếu, theo role NV và cư dân; thử SePay thật nếu có tài khoản | SHOULD | Biên bản QA |

## 3. Thứ tự triển khai và tích hợp

1. Mọi người pull `main`, tạo nhánh mới, bật MySQL bằng Docker.
2. Làm song song: Nguyên (N1–N4), Thành (T1–T2), Long (L1–L2), Tuấn (U1–U3). Long chốt API F07 sớm để Thành làm T3.
3. Merge vào `main` theo thứ tự: Nguyên → Long → Tuấn → Thành. Sau mỗi lần merge chạy `mvn test` (backend) và `npm run build` (frontend).
4. Cuối cùng cả nhóm QA toàn hệ thống theo 3 role (BQT, NV, CU_DAN) rồi chốt bản nộp.

## 4. Mẫu prompt khi dùng AI để code

```
Đọc docs/PHAN_CONG_TIEP_THEO.md (mục 0 và task <ID> của mình), docs/API_CONTRACT.md và
database/BlueMoonV1_schema_revised_3.sql. Làm task <ID> theo mẫu code hiện có
(ví dụ module thanh toán F06 hoặc F05). Viết test, cập nhật docs/API_CONTRACT.md nếu thêm
endpoint. Không đổi schema, không sửa module của người khác, không commit/push.
```
