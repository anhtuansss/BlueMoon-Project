# BlueMoon – Apartment Management System

Hệ thống quản lý chung cư BlueMoon là dự án Bài tập lớn môn **Kỹ thuật Phần mềm**.

Mục tiêu của dự án là xây dựng một ứng dụng hỗ trợ Ban quản trị và nhân viên quản lý các hoạt động của chung cư, tập trung vào quản lý căn hộ, hộ gia đình, cư dân, các khoản thu, thanh toán và những nghiệp vụ liên quan.

---

## 1. Công nghệ sử dụng

| Thành phần | Công nghệ |
|---|---|
| Frontend | ReactJS, JavaScript (JSX), Vite |
| UI | Tailwind CSS v4 |
| Routing | React Router DOM |
| Backend | Java Spring Boot |
| Build Backend | Maven Wrapper |
| ORM | Spring Data JPA |
| Database | MySQL 8.x |
| API | RESTful API |

---

## 2. Cấu trúc Repository

```text
<thư mục repository>/
├── frontend/                       # Ứng dụng giao diện (React + Vite)
│   ├── public/                     # Static assets (favicon)
│   ├── src/
│   │   ├── components/
│   │   │   ├── layout/             # ProtectedRoute (chặn route theo vai trò)
│   │   │   └── ui/                 # Các component giao diện dùng chung
│   │   ├── layouts/                # Khung ứng dụng: sidebar, header
│   │   ├── pages/                  # Các trang theo nhóm chức năng
│   │   ├── services/               # Gọi API Backend (apiClient, authService, ...)
│   │   ├── App.jsx                 # Routing
│   │   ├── main.jsx                # Entry point
│   │   └── index.css               # Global styles và design tokens
│   ├── .env.example                # Mẫu biến môi trường
│   ├── package.json
│   └── vite.config.js
│
├── backend/                        # Ứng dụng Backend (Spring Boot)
│   ├── src/main/java/com/bluemoon/
│   │   ├── controller/             # REST Controllers
│   │   ├── service/                # Service interfaces, impl/, report/ (xuất Excel/PDF), support/
│   │   ├── repository/             # Spring Data JPA Repositories
│   │   ├── entity/                 # JPA Entities (khớp schema r5)
│   │   ├── dto/                    # DTO request/response theo module
│   │   ├── security/               # JWT, người dùng hiện tại, giới hạn đăng nhập
│   │   ├── scheduler/              # Nhắc phí tự động theo lịch
│   │   ├── seed/                   # Dữ liệu khởi tạo khi chạy
│   │   ├── config/                 # Spring Security, CORS
│   │   ├── exception/              # Xử lý lỗi tập trung
│   │   └── BluemoonBackendApplication.java
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   └── fonts/                  # Font DejaVu cho PDF tiếng Việt
│   ├── src/test/                   # Unit, web và integration test
│   ├── .env.example
│   ├── pom.xml
│   ├── mvnw
│   └── mvnw.cmd
│
├── database/
│   ├── BlueMoonV1_schema_revised_5.sql   # Schema chuẩn
│   ├── migrations/r3_to_r5.sql           # Nâng cấp DB cũ
│   └── seed/demo_seed.sql                # Dữ liệu demo
│
├── docs/                           # SRS, hợp đồng API, báo cáo tổng kết
├── docker-compose.yml              # MySQL dùng chung
├── .env.example                    # Biến cho docker-compose
└── README.md
```

### Vai trò các thành phần chính

**Frontend**
- `pages/`: Chứa các trang giao diện theo từng nhóm chức năng.
- `components/`: Chứa các component có thể tái sử dụng.
- `layouts/`: Chứa layout chung, ví dụ sidebar và header.
- `services/`: Chứa các module giao tiếp với Backend.

**Backend**
- `controller/`: Tiếp nhận HTTP request và trả về response.
- `service/`: Xử lý logic nghiệp vụ.
- `repository/`: Truy vấn và thao tác dữ liệu thông qua Spring Data JPA.
- `entity/`: Ánh xạ các đối tượng Java với bảng trong database.
- `dto/`: Định nghĩa dữ liệu đầu vào và đầu ra của API.
- `security/`, `config/`: Xác thực JWT, phân quyền và CORS.
- `exception/`: Xử lý lỗi tập trung.

---

## 3. Các nhóm chức năng

Hệ thống được chia thành 9 nhóm chức năng chính:

| Mã | Nhóm chức năng | Mô tả |
|---|---|---|
| F01 | Đăng nhập và quản lý tài khoản | Đăng nhập, quản lý tài khoản và mật khẩu |
| F02 | Quản lý căn hộ | Quản lý thông tin và trạng thái căn hộ |
| F03 | Quản lý hộ gia đình và cư dân | Quản lý hộ gia đình, thành viên và thông tin cư dân |
| F04 | Quản lý biến động cư trú | Quản lý chuyển đến, chuyển đi, tạm trú, tạm vắng và lịch sử cư trú |
| F05 | Quản lý khoản thu | Quản lý các khoản thu bắt buộc và đóng góp tự nguyện |
| F06 | Quản lý thanh toán | Theo dõi, ghi nhận và quản lý các giao dịch thanh toán |
| F07 | Thống kê và báo cáo | Tổng hợp tình hình thu, đã thu và còn nợ |
| F08 | Thông báo | Quản lý thông báo và nhắc phí |
| F09 | Quản lý phản ánh | Tiếp nhận và xử lý phản ánh của cư dân |

---

## 4. Hướng dẫn cài đặt và khởi chạy

### 4.1. Yêu cầu môi trường

Cài đặt các công cụ sau trước khi chạy dự án:

| Công cụ | Phiên bản |
|---|---|
| Node.js | 20.19+ hoặc 22.12+ (Vite 8 không chạy trên Node 18) |
| npm | Đi kèm Node.js |
| Java JDK | 21+ (`pom.xml` biên dịch cho Java 21) |
| Docker Desktop | Khuyến nghị: chạy MySQL cho cả nhóm bằng một lệnh (hoặc tự cài MySQL 8.x) |
| Git | Phiên bản mới nhất |

Kiểm tra môi trường:

```bash
node -v
npm -v
java -version
git --version
```

### 4.2. Clone repository

```bash
git clone <repository-url>
cd BlueMoon-Project
```

Thay `<repository-url>` bằng URL repository Git của nhóm.

### 4.3. Khởi chạy Backend

**Bước 1: Cấu hình database**

**Cách A (khuyến nghị): MySQL bằng Docker, cả nhóm dùng chung một cấu hình.** Từ thư mục gốc repository:

```powershell
copy .env.example .env
```

Mở `.env` và đổi `MYSQL_ROOT_PASSWORD` (và `MYSQL_PORT` nếu cổng 3306 đã bận). Rồi chạy:

```powershell
docker compose up -d
```

Lần đầu (volume còn trống) MySQL tự chạy `database/BlueMoonV1_schema_revised_5.sql` rồi nạp dữ liệu demo
`database/seed/demo_seed.sql`. Muốn xóa sạch và dựng lại từ đầu: `docker compose down -v` rồi `docker compose up -d`.
DB cũ đang ở schema r3 thì nâng cấp bằng `database/migrations/r3_to_r5.sql`.

**Mailpit (xem thư OTP khi demo).** `docker compose up -d` bật thêm **Mailpit**, một máy chủ SMTP giả cho môi trường dev:
mọi email backend gửi ra đều nằm lại trong Mailpit, không gửi tới địa chỉ thật. Mở http://localhost:8025 để đọc thư OTP của
chức năng "Quên mật khẩu" (SMTP lắng nghe ở cổng 1025, cả hai cổng chỉ mở trên `127.0.0.1`). Để backend gửi thư tới Mailpit,
đặt trong `backend/.env`: `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_USERNAME=dev`, `MAIL_PASSWORD=dev`
(backend luôn bật xác thực SMTP và Mailpit nhận mọi tài khoản). Thư có thể đến chậm vài giây; Mailpit giữ thư trong bộ nhớ nên
tắt container là mất thư. Chỉ các tài khoản có email trong hồ sơ mới nhận được OTP (xem bảng tài khoản demo bên dưới).

**Tài khoản demo** (chỉ dùng ở máy local, không cần đổi mật khẩu khi đăng nhập lần đầu):

| Vai trò | Tên đăng nhập | Mật khẩu | Email |
|---|---|---|---|
| Ban quản trị (BQT) | `bqt.khanh` | `bluemoon26` | khanh.tranquoc@example.com |
| Nhân viên (NV) | `nv.thuha` | `bluemoon26` | ha.nguyenthithu@example.com |
| Cư dân (căn A-101) | `cudan.hoang` | `bluemoon26` | hoang.leminh@example.com |

Dữ liệu demo là giả lập (email dùng tên miền `@example.com`): 8 căn hộ, 7 hộ, 20 người; đợt thu Phí quản lý và
Phí dịch vụ tháng 10, 11, 12/2026 (tháng 10 đã thu đủ, tháng 11 còn 3 khoản quá hạn, tháng 12 đang thu; hộ A-101
còn nợ 2 khoản tháng 12); 3 quỹ đóng góp; thông báo và khiếu nại của tài khoản cư dân.

**Cách B: tự cài MySQL.** Tạo database và bảng bằng script chuẩn, rồi (tùy chọn) nạp dữ liệu demo:

```bash
mysql -u root -p < database/BlueMoonV1_schema_revised_5.sql
mysql -u root -p --default-character-set=utf8mb4 < database/seed/demo_seed.sql
```

Backend không tự tạo hay sửa bảng; tên bảng và cột trong code khớp nguyên văn với script này.

**Bước 2: Cấu hình biến môi trường**

Backend sử dụng các biến môi trường sau:

| Biến | Giá trị mặc định | Mô tả |
|---|---|---|
| `SERVER_PORT` | `8080` | Cổng chạy Backend |
| `DB_HOST` | `localhost` | Địa chỉ MySQL |
| `DB_PORT` | `3306` | Cổng MySQL |
| `DB_NAME` | `BlueMoonV1` | Tên database |
| `DB_USERNAME` | `root` | Tài khoản MySQL |
| `DB_PASSWORD` | Trống | Mật khẩu MySQL |
| `JPA_DDL_AUTO` | `none` | Giữ `none` hoặc `validate`, schema do script SQL quản lý |
| `APP_JWT_SECRET` | Không có, bắt buộc | Khóa ký JWT, tối thiểu 32 ký tự |
| `SEPAY_*` | Trống | Cấu hình thanh toán QR, xem mục 4.5 |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `APP_MAIL_FROM` | Trống | SMTP gửi OTP quên mật khẩu. Để trống `MAIL_HOST` khi demo |
| `APP_MAIL_LOG_OTP` | `true` | Ghi OTP vào log backend (dùng khi demo không có SMTP); đặt `false` khi gửi mail thật |

Sao chép `backend/.env.example` thành `backend/.env` và điền giá trị (khớp với `.env` ở thư mục gốc nếu dùng Docker).
Chạy backend từ thư mục `backend` thì file `backend/.env` được đọc tự động; biến môi trường của hệ điều hành/IDE vẫn được ưu tiên hơn.
Các biến `SEPAY_*` xem mục 4.5.

**JWT:** bắt buộc đặt `APP_JWT_SECRET` trong `backend/.env` (tối thiểu 32 ký tự, mỗi môi trường một giá trị riêng, không commit); thiếu thì backend không khởi động. Tạo nhanh: `openssl rand -base64 48`.

Không commit thông tin đăng nhập database hoặc credentials lên Git.

**Bước 3: Chạy Backend**

Trên Windows PowerShell hoặc CMD:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Trên macOS/Linux:

```bash
cd backend
./mvnw spring-boot:run
```

Khi khởi động thành công, Backend mặc định chạy tại:

- Base URL: `http://localhost:8080`
- Health check: `http://localhost:8080/api/health`

Có thể truy cập endpoint health check trên trình duyệt để kiểm tra Backend.

### 4.4. Khởi chạy Frontend

Mở một terminal khác tại thư mục gốc của repository.

**Bước 1: Cài đặt dependencies**

```bash
cd frontend
npm install
```

**Bước 2: Cấu hình biến môi trường**

Tạo file `.env` trong thư mục `frontend/`:

```env
VITE_API_BASE_URL=http://localhost:8080/api/v1
```

Có thể tham khảo `frontend/.env.example`.

**Bước 3: Chạy Frontend**

```bash
npm run dev
```

Frontend mặc định chạy tại:

`http://localhost:5173`

Cổng 5173 được cố định (`strictPort` trong `vite.config.js`): nếu cổng đang bận, `npm run dev` báo lỗi thay vì tự
chuyển sang cổng khác, vì Backend chỉ cho phép CORS từ các địa chỉ khai báo trong `CORS_ALLOWED_ORIGINS`
(mặc định `http://localhost:5173,http://localhost:3000`). Muốn chạy ở cổng khác, ví dụ 5174: chạy
`npm run dev -- --port 5174` và thêm `http://localhost:5174` vào `CORS_ALLOWED_ORIGINS` trong `backend/.env`.

---

### 4.5. Thanh toán QR qua SePay

Thanh toán QR dùng tài khoản ngân hàng thật nối với SePay (không còn chế độ giả lập). Trong `backend/.env` đặt:

| Biến | Ý nghĩa |
|---|---|
| `SEPAY_BANK_ID` | Mã ngân hàng theo VietQR, ví dụ `MBBank`, `VCB`, `TPBank` |
| `SEPAY_BANK_ACCOUNT_NUMBER` | Số tài khoản nhận tiền (hoặc số tài khoản ảo VA nếu ngân hàng dùng VA) |
| `SEPAY_BANK_ACCOUNT_NAME` | Tên chủ tài khoản, in trên mã QR |
| `SEPAY_API_KEY` | API key đặt ở mục cấu hình webhook của SePay |
| `SEPAY_QR_TIMEOUT_MINUTES` | Thời hạn của một mã QR (mặc định 30) |

Thiếu số/tên tài khoản thì không tạo được QR (lỗi `SEPAY_NOT_CONFIGURED`); thiếu API key thì mọi webhook bị từ chối (401).

Cấu hình bên SePay (my.sepay.vn > Webhooks > Thêm webhook):

1. Sự kiện: **Có tiền vào**. Kiểu chứng thực: **API Key**, điền đúng giá trị `SEPAY_API_KEY`.
2. URL nhận: `https://<địa-chỉ-public>/api/v1/integrations/sepay/webhook`. SePay không gọi được `localhost`, nên khi chạy trên máy cá nhân cần mở đường hầm, ví dụ `cloudflared tunnel --url http://localhost:8080` hoặc `ngrok http 8080`, rồi dùng địa chỉ https nó cấp.
3. Thử: vào trang **Thanh toán**, mở QR của một khoản phí, chuyển đúng số tiền với nội dung là mã tham chiếu (`BM...`). Khung QR tự chuyển sang "Đã nhận tiền" khi SePay báo về; giao dịch xem ở tab **Giao dịch ngân hàng**.

Giao dịch sai số tiền, sai tài khoản hoặc QR đã hết hạn được lưu là `INVALID`; không có mã tham chiếu là `UNMATCHED`. BQT/NV xử lý tay các giao dịch này. SePay gửi lại cùng giao dịch thì chỉ ghi nhận một lần. BQT có thể **hủy phiếu thu** trong chi tiết phiếu, công nợ quay lại chưa nộp.

Chạy test tích hợp (cần MySQL, tự dựng DB `bluemoon_it` riêng, không đụng DB demo):

```powershell
cd backend
$env:BLUEMOON_IT_DB_PORT="3306"; $env:BLUEMOON_IT_DB_PASSWORD="<mật khẩu MYSQL_ROOT_PASSWORD>"
.\mvnw.cmd test "-Dtest=*IntegrationTest"
```

## 5. Các lệnh thường dùng

### Frontend

Chạy tại thư mục `frontend/`:

| Lệnh | Mục đích |
|---|---|
| `npm install` | Cài đặt dependencies |
| `npm run dev` | Chạy môi trường development |
| `npm run build` | Build ứng dụng |
| `npm run lint` | Kiểm tra lint |

### Backend

Chạy tại thư mục `backend/`:

| Lệnh | Mục đích |
|---|---|
| `.\mvnw.cmd spring-boot:run` | Chạy Backend trên Windows |
| `./mvnw spring-boot:run` | Chạy Backend trên macOS/Linux |
| `.\mvnw.cmd test` | Chạy test trên Windows |
| `./mvnw test` | Chạy test trên macOS/Linux |
| `.\mvnw.cmd clean package` | Build Backend trên Windows |
| `./mvnw clean package` | Build Backend trên macOS/Linux |

`mvnw test` không cần MySQL: unit test và web test chạy ngay, còn các test tích hợp (`*IntegrationTest`) tự bỏ qua
khi chưa đặt biến `BLUEMOON_IT_DB_PORT`. Muốn chạy đủ toàn bộ test (gồm test tích hợp với MySQL thật), đặt biến như
hướng dẫn cuối mục 4.5 rồi chạy `.\mvnw.cmd test`.

---

## 6. Trạng thái phát triển hiện tại

Các nhóm chức năng F01–F09 đã có ở cả Backend và Frontend. Frontend gọi API thật (JWT), dữ liệu lưu trong MySQL;
không còn dùng mock data.

- **Xác thực:** đăng nhập JWT, đăng xuất, đổi mật khẩu, quên mật khẩu bằng OTP qua email (môi trường dev xem thư ở Mailpit;
  khi chưa cấu hình SMTP thì OTP ghi vào log backend), tùy chọn "Ghi nhớ đăng nhập".
- **Phân quyền** theo vai trò BQT, NV, Cư dân ở cả Backend và route giao diện; cư dân chỉ xem được dữ liệu của hộ mình.
- **Thanh toán:** thu tiền mặt/chuyển khoản, mã VietQR, đối soát tự động qua webhook SePay, hủy phiếu thu (chỉ BQT).
- **Thông báo:** gửi thông báo trong ứng dụng, nhắc phí thủ công và tự động theo lịch (08:00 hằng ngày, cấu hình ở trang
  Thông báo; tắt bằng `app.reminders.enabled=false`). Thông báo và khiếu nại không gửi email.
- **Báo cáo:** dashboard, thống kê thu phí và đóng góp, xuất báo cáo thu phí ra Excel và PDF (BQT/NV).

### Các route giao diện

| Route | Màn hình | Vai trò |
|---|---|---|
| `/login` | Đăng nhập, quên mật khẩu | Tất cả |
| `/dashboard` | Dashboard quản lý | BQT, NV |
| `/resident-portal` | Hồ sơ của tôi (trang chính của cư dân) | Cư dân |
| `/apartments` | Căn hộ | Tất cả (cư dân chỉ thấy căn của mình) |
| `/residents` | Hộ gia đình và cư dân | Tất cả (theo quyền) |
| `/residency` | Biến động cư trú | BQT, NV |
| `/fees` | Đợt thu, khoản thu, đóng góp | Tất cả (theo quyền) |
| `/payments` | Thu phí, QR, giao dịch ngân hàng | Tất cả (theo quyền) |
| `/reports` | Thống kê và xuất báo cáo | BQT, NV |
| `/notices` | Thông báo và nhắc phí | Tất cả |
| `/issues` | Khiếu nại | Tất cả |
| `/accounts` | Quản lý tài khoản | BQT, NV (NV chỉ tạo tài khoản cư dân) |

### Kiểm thử

Backend có 229 test (54 test tích hợp), gồm unit, web/bảo mật và test tích hợp với MySQL; xem mục 5 để chạy.
