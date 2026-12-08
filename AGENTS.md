# AGENTS.md — Hướng dẫn cho AI coding agent (BlueMoon)

Dự án BTL môn Kỹ thuật Phần mềm: hệ thống quản lý chung cư. Backend Spring Boot + JPA + MySQL (`backend/`), frontend React + Vite + Tailwind (`frontend/`). Trả lời và viết comment/commit bằng tiếng Việt, tên code bằng tiếng Anh.

## Đọc trước khi làm

1. `docs/PHAN_CONG_TIEP_THEO.md` — task của từng người, quy tắc chung. Chỉ làm task được giao.
2. `docs/API_CONTRACT.md` — hợp đồng API. `database/BlueMoonV1_schema_revised_3.sql` — schema chuẩn. `docs/SRS.md` — yêu cầu.
3. Đọc code module tương tự có sẵn trước khi viết mới (mẫu backend: F06 payment, F05 fee campaign; mẫu frontend: `PaymentsPage.jsx`, `services/paymentService.js`).

## Nguyên tắc làm việc

- **Không dựa vào báo cáo cũ hay tên file để kết luận "xong".** Chưa chạy test hoặc chưa mở trình duyệt kiểm tra thì ghi "chưa kiểm chứng".
- **Đúng phạm vi:** chỉ sửa file thuộc task và module của người đang giao. Cần đổi module khác, schema, `SecurityConfig` hay `docs/API_CONTRACT.md` ngoài task thì dừng lại và báo người dùng.
- **Thay đổi nhỏ nhất đủ giải quyết.** Không refactor, không đổi tên, không thêm thư viện/tính năng ngoài yêu cầu BTL.
- **Không tự commit, push, merge, xóa branch, force-push** trừ khi người dùng yêu cầu rõ. Làm trên nhánh tạo từ `main`, không làm trực tiếp trên `main`.
- Trước khi sửa, kiểm tra `git status` để không ghi đè code chưa commit của người khác.
- Không tạo file báo cáo, tài liệu mới nếu không được yêu cầu. Không để file log, `target/`, `node_modules/` vào commit.

## Backend

- Luồng: `controller` → `service` (interface) → `service/impl` → `repository`; DTO ở `dto/<module>`; lỗi nghiệp vụ ném `AppException`, xử lý chung ở `GlobalExceptionHandler`.
- Prefix API `/api/v1`. Role: `BQT`, `NV`, `RESIDENT` (cư dân). Mỗi endpoint phải khai báo phân quyền rõ và có test RBAC (mẫu `SecurityRbacTest`). Cư dân chỉ được thấy dữ liệu của chính mình.
- Entity khớp đúng bảng trong schema. Không dùng `ddl-auto` để tự sinh/sửa bảng; muốn đổi schema phải báo cả nhóm.
- Validate input ở DTO (`@Valid`); request sai trả 4xx, không để lỗi 500. Thao tác nhiều bước ghi DB dùng `@Transactional`. Tiền dùng `BigDecimal`.
- Không hard-code khóa/mật khẩu. Cấu hình SePay qua biến môi trường (`SEPAY_*`); mock webhook chỉ bật ở dev (`SEPAY_MOCK_ENABLED`).
- Chạy test: `cd backend && ./mvnw test`. Test tích hợp cần MySQL (`docker compose up -d` ở thư mục gốc) và biến `BLUEMOON_IT_DB_PORT`, `BLUEMOON_IT_DB_PASSWORD` (lấy theo `.env`; xem chú thích trong `IntegrationTestSupport`). Thiếu biến thì phần lớn test tích hợp bị bỏ qua hoặc lỗi vì môi trường; nói rõ điều đó khi báo cáo.

## Frontend

- Gọi API qua `frontend/src/services/*` và `apiClient.js` (token JWT lấy từ phiên đăng nhập). Phần đã có API thì không dùng `src/data/mock.js`.
- Dùng component có sẵn ở `components/ui`; style bằng Tailwind theo các trang hiện có.
- Mọi trang phải xử lý: loading, lỗi từ API, danh sách rỗng, và ẩn/hiện chức năng theo role.
- Kiểm tra: `cd frontend && npm run build` và `npm run lint`.

## Trước khi báo "xong"

- Test liên quan đã chạy, ghi rõ số pass/fail và test nào chưa chạy được.
- Chức năng có UI phải được mở trên trình duyệt thử theo đúng role (BQT, NV, RESIDENT), kể cả trường hợp lỗi.
- Cập nhật `docs/API_CONTRACT.md` nếu thêm/đổi endpoint (và báo người dùng vì file này dùng chung).
- Báo cáo ngắn: đã làm gì, file nào đổi, kiểm chứng bằng cách nào, còn gì chưa làm hoặc chưa kiểm chứng.

## Cấm

- Nhập hoặc in ra mật khẩu, API key, token thật; commit file `.env`.
- Gọi SePay/ngân hàng thật hoặc thực hiện giao dịch tiền thật khi test; dùng mock webhook.
- Xóa dữ liệu hoặc bảng trong DB dùng chung; chỉ thao tác trên DB local của mình.
