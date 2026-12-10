# BlueMoon V1 — API Contract F03–F05–F06–F07

> **Tài liệu cho AI coding agent và thành viên triển khai.** Đọc file này cùng `BlueMoonV1_schema_revised_5.sql` trước khi code. Đây là contract tích hợp giữa các module, không phải tài liệu hướng dẫn kiến trúc tổng thể.

## 1. Quy tắc bắt buộc khi vibecode

1. **Không tự ý đổi** tên bảng/cột, enum, endpoint, request/response field hoặc business rule trong file này.
2. Database baseline là `BlueMoonV1_schema_revised_5.sql`. Không tạo lại bảng hoặc thêm field nếu schema chưa có; nếu thật sự cần thay đổi, đề xuất migration và cập nhật contract trước.
3. Backend là **Spring Boot modular monolith**. Module gọi nhau qua service/interface nội bộ, không gọi HTTP đến chính backend.
4. Không query hoặc sửa trực tiếp bảng do module khác sở hữu. Dùng service contract ở mục 6.
5. Không hard-code tài khoản ngân hàng, JWT secret, SePay credential hoặc dữ liệu cá nhân thật.
6. Mọi thao tác tạo campaign/nghĩa vụ/thanh toán/đảo thanh toán phải có transaction phù hợp; không để dữ liệu cập nhật một nửa.
7. Viết test cho business rule trước khi coi task hoàn thành. Không chỉ tạo Controller/DTO rồi đánh dấu done.

## 2. Quy ước API chung

| Mục | Quy ước |
|---|---|
| Prefix | `/api/v1` |
| Content type | `application/json; charset=utf-8` |
| Auth | `Authorization: Bearer <JWT>`; webhook SePay dùng xác thực webhook riêng |
| Role | `BQT`, `NV`, `RESIDENT` |
| JSON | `camelCase` |
| ID | Trả về dạng string dù DB dùng `BIGINT UNSIGNED` |
| Tiền VND | Số nguyên, không dùng float/double |
| Diện tích/đơn giá | Decimal; xử lý bằng `BigDecimal` |
| Date | `YYYY-MM-DD` |
| Date-time | ISO-8601; thống nhất UTC ở backend |
| Pagination | `page=0`, `size=20`, tối đa `100` |

**Response thành công**

```json
{ "data": { "id": "123" } }
```

**Response danh sách**

```json
{
  "data": {
    "items": [], "page": 0, "size": 20,
    "totalElements": 0, "totalPages": 0
  }
}
```

**Response lỗi**

```json
{
  "error": {
    "code": "OBLIGATION_ALREADY_PAID",
    "message": "Nghĩa vụ này đã được thanh toán.",
    "details": []
  }
}
```

HTTP status: `200` đọc/cập nhật; `201` tạo mới; `400` validation; `401` chưa xác thực; `403` không đủ quyền/phạm vi; `404` không tìm thấy; `409` xung đột trạng thái/trùng; `422` dữ liệu hợp lệ về định dạng nhưng không thỏa nghiệp vụ; `500` lỗi server.

## 3. Quy tắc nghiệp vụ xuyên module

- **Khoản thu bắt buộc gắn với căn hộ**, dùng `apartment_id`; không gắn công nợ vào `household_id`.
- Phí dịch vụ mặc định `2.500 VND/m²/tháng`; phí quản lý mặc định `7.000 VND/m²/tháng`.
- Công thức: `amountDue = ROUND(areaSnapshot × appliedUnitPrice, 0)` VND. Dùng `BigDecimal` và `RoundingMode.HALF_UP`.
- Snapshot `area`, `unitPrice`, `amountDue` khi sinh nghĩa vụ. Không lấy diện tích/đơn giá từ frontend để quyết định số tiền.
- Tạo khoản thu cho `ONE_APARTMENT` hoặc `ALL_ACTIVE`. `ALL_ACTIVE` gồm căn hộ đang hoạt động kể cả căn hộ trống; loại căn hộ `is_active=false`.
- Một `FeeObligation` chỉ thanh toán **một lần và đủ 100%**. Không có partial payment.
- Tiền mặt/chuyển khoản thường do BQT/NV ghi nhận sau khi kiểm tra. QR chỉ tạo `PaymentRequest`; tạo QR không có nghĩa là đã thanh toán.
- Chỉ webhook SePay được xác thực, tiền vào đúng tài khoản, khớp duy nhất mã tham chiếu và đúng số tiền mới tự động tạo Payment.
- Đóng góp tự nguyện dùng `DonationCampaign`; chỉ ghi nhận số tiền thực tế đã nhận. Không tạo `FeeObligation`, không tính khoản chưa đóng thành công nợ.
- Chỉ BQT được hủy khoản thu và đảo/hủy hiệu lực bản ghi thanh toán. Không xóa vật lý lịch sử thanh toán.
- BQT/NV xem dữ liệu toàn hệ thống. Cư dân chỉ xem dữ liệu căn hộ hiện tại của chính mình; backend tự xác định căn hộ từ tài khoản, không tin `apartmentId` client gửi lên.

## 4. Contract theo module

### 4.1. F03 — Căn hộ, hộ gia đình, cư dân (Thành)

**F03 sở hữu:** `Apartment`, `Person`, `Household`, `HouseholdPerson`, `HouseholdApartment`, `ResidenceChange`, `ResidentChangeRequest`.

| Method | Endpoint | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/apartments` | BQT/NV; cư dân theo phạm vi của mình | Lọc `isActive`, `keyword`; phân trang |
| GET | `/apartments/{apartmentId}` | BQT/NV; cư dân theo phạm vi của mình | Chi tiết căn hộ |
| GET | `/apartments/{apartmentId}/residents` | BQT/NV; cư dân trong phạm vi | Cư dân hiện tại liên quan căn hộ |
| GET/POST | `/residents` | BQT/NV | Tra cứu/tạo hồ sơ |
| GET/PATCH | `/residents/{personId}` | BQT/NV; cư dân với hồ sơ của mình | Xem/cập nhật hồ sơ được phép |
| GET/POST | `/households` | BQT/NV | Tra cứu/tạo hộ |
| POST | `/households/{householdId}/members` | BQT/NV | Thêm thành viên |
| GET | `/me/residence` | RESIDENT | Hồ sơ và căn hộ hiện tại của tài khoản |
| GET | `/apartments/{apartmentId}/households` | BQT/NV | Các hộ đã và đang ở căn hộ: `householdId`, `householdName`, `startDate`, `endDate` |
| POST | `/apartments` | BQT/NV | `{ apartmentNumber, area }` |
| PUT | `/apartments/{apartmentId}` | BQT/NV | `{ apartmentNumber, area }`; không đổi trạng thái |
| DELETE | `/apartments/{apartmentId}` | BQT/NV | Ngừng sử dụng (không xóa vật lý); `409` nếu còn hộ hoặc người tạm trú |
| POST | `/apartments/{apartmentId}/activate` | BQT/NV | Kích hoạt lại căn hộ |
| GET | `/households/{householdId}` | BQT/NV | Chi tiết hộ |
| PATCH | `/households/{householdId}` | BQT/NV | `{ householdName?, contactPhone? }`; `contactPhone` rỗng để xóa; chỉ hộ đang hoạt động |
| POST | `/households/{householdId}/move-out` | BQT/NV | Cả hộ chuyển đi: `{ effectiveDate?, notes? }` |
| POST | `/households/{householdId}/members/{personId}/move-out` | BQT/NV | Một thành viên chuyển đi: `{ effectiveDate?, notes? }` |
| GET | `/households/{householdId}/history` | BQT/NV | Lịch sử căn hộ và thành viên của hộ |
| GET | `/residence-changes` | BQT/NV | Lọc `changeType`, `personId`, `apartmentId`, `keyword`; phân trang |
| POST | `/residence-changes` | BQT/NV | Chỉ `TEMPORARY_RESIDENCE`/`TEMPORARY_ABSENCE`: `{ personId, apartmentId, changeType, effectiveFrom, effectiveTo?, notes? }` |
| POST | `/residence-changes/{residenceChangeId}/end` | BQT/NV | `{ effectiveTo }` bắt buộc, không ở tương lai; áp dụng khi chưa kết thúc hoặc ngày kết thúc dự kiến còn ở tương lai |

`MOVE_IN` và `MOVE_OUT` được ghi tự động khi thêm thành viên hoặc cho chuyển đi. Khi chuyển đi, đợt tạm vắng còn hiệu lực (chưa kết thúc hoặc ngày kết thúc còn ở tương lai) được đóng theo ngày chuyển đi. Khi vào hộ, đợt tạm trú còn hiệu lực tại căn hộ đó được đóng theo ngày vào hộ. Đợt đã kết thúc không bị sửa: ngày chuyển đi hoặc ngày vào hộ nằm trước ngày kết thúc của đợt đó bị từ chối (`400 INVALID_END_DATE` / `INVALID_START_DATE`).

DTO căn hộ F05 cần dùng:

```json
{
  "apartmentId": "101",
  "apartmentNumber": "A-101",
  "area": 70.5,
  "isActive": true
}
```

`GET /apartments?isActive=true` trả căn hộ đang hoạt động kể cả căn hộ chưa có hộ/cư dân.

**Service nội bộ F03 cung cấp:**

```java
public interface ApartmentQueryService {
    List<BillableApartmentSnapshot> findAllActiveApartments();
    BillableApartmentSnapshot getActiveApartment(String apartmentId);
    ResidentApartmentScope getCurrentApartmentForAccount(Long accountId);
}
```

`BillableApartmentSnapshot`: `apartmentId`, `apartmentNumber`, `area`, `isActive`.
`ResidentApartmentScope`: `accountId`, `personId`, `apartmentId` (có thể null nếu chưa có căn hộ hiện tại).

F05/F06/F07 không tự join bảng cư trú để suy ra căn hộ. Dùng service trên.

### 4.2. F05 — Khoản thu và đóng góp (Long)

**F05 sở hữu:** `FeeType`, `CollectionCampaign`, `FeeObligation`, `DonationCampaign`, `FeeObligationHistory`.

| Method | Endpoint | Quyền |
|---|---|---|
| GET | `/fee-types` | BQT/NV |
| PATCH | `/fee-types/{feeTypeId}/default-price` | BQT |
| POST | `/fee-campaigns/preview` | BQT/NV |
| POST | `/fee-campaigns` | BQT/NV |
| GET | `/fee-campaigns` và `/fee-campaigns/{campaignId}` | BQT/NV; cư dân chỉ dữ liệu liên quan căn hộ mình |
| PATCH | `/fee-campaigns/{campaignId}` | BQT/NV; chỉ sửa tên, hạn nộp, mô tả theo trạng thái |
| POST | `/fee-campaigns/{campaignId}/cancel` | BQT |
| GET | `/fee-obligations` và `/fee-obligations/{obligationId}` | BQT/NV; cư dân chỉ nghĩa vụ căn hộ mình |
| POST | `/donation-campaigns` | BQT/NV |
| GET | `/donation-campaigns` và `/donation-campaigns/{id}` | BQT/NV; cư dân chỉ xem đợt được phép |
| POST | `/donation-campaigns/{id}/activate` | BQT/NV |
| POST | `/donation-campaigns/{id}/close` | BQT/NV |
| POST | `/donation-campaigns/{id}/cancel` | BQT/NV |

**Preview khoản thu** — không ghi DB:

`POST /fee-campaigns/preview?page=0&size=50`

```json
{
  "feeTypeId": "2",
  "campaignName": "Phí quản lý tháng 11/2026",
  "feePeriod": "2026-11",
  "collectionStartDate": "2026-11-18",
  "dueDate": "2026-11-30",
  "description": "Phí quản lý tháng 11",
  "target": { "mode": "ALL_ACTIVE" }
}
```

Hoặc `target: { "mode": "ONE_APARTMENT", "apartmentId": "101" }`.

Response preview trả `appliedUnitPrice`, `apartmentCount`, `totalAmount`, danh sách item gồm `apartmentId`, `apartmentNumber`, `areaSnapshot`, `unitPriceSnapshot`, `amountDue`.

**Tạo khoản thu:** body giống preview. Backend tự truy vấn lại diện tích/đơn giá, tạo `CollectionCampaign` và toàn bộ `FeeObligation` trong một transaction. Chỉ tạo nghĩa vụ cho căn hộ target đang active. Không dùng dữ liệu preview do client gửi lại để ghi DB.

**Ràng buộc schema:** `UNIQUE(fee_type_id, fee_period)` khiến một loại phí chỉ có một campaign trong một kỳ, kể cả campaign cũ đã `CANCELLED`. Khi trùng trả `409 DUPLICATE_FEE_CAMPAIGN`. Không tự đổi constraint.

Không cho sửa snapshot `feeTypeId`, `feePeriod`, `appliedUnitPrice`, `areaSnapshot`, `unitPriceSnapshot`, `amountDue` sau khi tạo. Chỉ BQT hủy khoản thu; không xóa vật lý. Không cho hủy campaign có Payment `CONFIRMED` còn hiệu lực; phải xử lý đảo thanh toán đúng quy trình trước.

**Đóng góp tự nguyện:** body tạo campaign gồm `campaignName`, `description`, `startDate`, `endDate`, `targetAmount` (nullable). Campaign bắt đầu `DRAFT`, gọi `/activate` để chuyển sang nhận đóng góp. Không sinh `FeeObligation`. Việc ghi nhận tiền thực tế thuộc F06.

### 4.3. F06 — Thu tiền, QR, SePay (Tuấn)

**F06 sở hữu:** `Payment`, `PaymentRequest`, `BankTransaction`.

Enum đúng schema:

- `Payment.payment_status`: `CONFIRMED`, `REVERSED`.
- `Payment.payment_method`: `CASH`, `BANK_TRANSFER`, `QR`.
- `Payment.payment_source`: `MANUAL`, `AUTOMATIC`.
- `PaymentRequest.status`: `PENDING`, `MATCHED`, `EXPIRED`, `CANCELLED`.
- `BankTransaction.processing_status`: `RECEIVED`, `MATCHED`, `UNMATCHED`, `INVALID`.

| Method | Endpoint | Quyền |
|---|---|---|
| POST | `/fee-obligations/{id}/payments` | BQT/NV |
| POST | `/donation-campaigns/{id}/payments` | BQT/NV |
| POST | `/fee-obligations/{id}/payment-requests` | RESIDENT, căn hộ hiện tại |
| POST | `/donation-campaigns/{id}/payment-requests` | RESIDENT, căn hộ hiện tại |
| GET | `/payment-requests/{id}` | Người tạo và BQT/NV theo quyền |
| POST | `/integrations/sepay/webhook` | SePay đã xác thực; không dùng JWT user |
| GET | `/bank-transactions` và `/bank-transactions/{id}` | BQT/NV theo quyền |
| POST | `/bank-transactions/{id}/resolve` | BQT/NV theo quyền xử lý ngoại lệ |
| POST | `/payments/{id}/reverse` | Chỉ BQT |

**Ghi nhận phí bắt buộc thủ công** — `POST /fee-obligations/{id}/payments`:

```json
{
  "amount": 493500,
  "method": "CASH",
  "paidAt": "2026-11-18T07:00:00Z",
  "payerPersonId": "25"
}
```

`amount` phải bằng đúng `amount_due`; `method` chỉ `CASH` hoặc `BANK_TRANSFER`. Backend tự lấy `apartmentId`, `obligationId`, `recordedBy`; tạo Payment `CONFIRMED/MANUAL`; chuyển obligation sang `PAID` trong transaction. Từ chối nếu đã thanh toán, bị hủy, hoặc số tiền thiếu/thừa.

**Ghi nhận đóng góp thủ công** — `POST /donation-campaigns/{id}/payments`:

```json
{
  "apartmentId": "101",
  "amount": 200000,
  "method": "CASH",
  "paidAt": "2026-11-18T07:00:00Z",
  "payerPersonId": "25"
}
```

Số tiền thực nhận phải `> 0`; tạo Payment với `donationCampaignId`, `obligationId=null`, `payment_status=CONFIRMED`, `payment_source=MANUAL`. Không sinh nghĩa vụ phí.

**Tạo QR:**

- QR phí: `POST /fee-obligations/{id}/payment-requests`; không nhận số tiền từ client, lấy amount từ obligation.
- QR donation: `POST /donation-campaigns/{id}/payment-requests` với `{ "amount": 200000 }`; amount do cư dân chọn và phải `>0`.
- Backend lấy căn hộ từ F03 và gán `createdBy` là account đang đăng nhập. QR trả `paymentRequestId`, `amount`, `paymentReference`, `status`, `expiresAt`, thông tin tài khoản nhận và QR image URL.
- Một obligation chỉ có tối đa một PaymentRequest `PENDING` nhờ unique generated column. Nếu request còn hiệu lực đã tồn tại, trả request đó.
- Tạo/quét QR không tạo Payment và không đổi obligation sang `PAID`.

**Webhook SePay:**

- Payload thật và cơ chế xác thực phải theo tài liệu sản phẩm SePay mà nhóm sử dụng. Tạo adapter chuyển payload ngoài thành DTO nội bộ; không giả định chữ ký/payload nếu chưa xác minh.
- Xác thực trước khi xử lý. `external_transaction_id` là khóa idempotency (unique).
- Chỉ giao dịch `direction=IN`, đúng tài khoản nhận, khớp đúng một PaymentRequest `PENDING`, chưa hết hạn, đúng reference và amount mới tạo Payment `CONFIRMED/QR/AUTOMATIC`.
- Giao dịch hợp lệ nhưng không khớp: lưu `BankTransaction` `UNMATCHED` hoặc `INVALID`, không tạo Payment, không đổi obligation sang `PAID`.
- Webhook lặp cùng external ID không tạo thêm BankTransaction/Payment.

**Đảo thanh toán:** `POST /payments/{id}/reverse` với `{ "reason": "..." }`. Chỉ BQT. Giữ bản ghi, chuyển `payment_status=REVERSED`, set `reversedBy`, `reversedAt`, `reversalReason`. Nếu là phí bắt buộc, tính lại obligation về `UNPAID` hoặc `OVERDUE`. Nếu là donation, giảm tổng nhận thực tế. Thao tác cùng transaction.

### 4.4. F07 — Tra cứu và thống kê (Long)

**F07 chỉ đọc/tổng hợp**, không tự tạo hoặc sửa Payment/FeeObligation.

| Method | Endpoint | Quyền/nội dung |
|---|---|---|
| GET | `/reports/dashboard` | BQT/NV; KPI tổng quan, biểu đồ thu theo kỳ và đợt thu gần đây |
| GET | `/reports/mandatory-fees/summary` | BQT/NV; tổng phải thu/đã thu/còn phải thu kèm nhóm theo kỳ, đợt thu, căn hộ |
| GET | `/reports/mandatory-fees/obligations` | BQT/NV; tra cứu phân trang danh sách nghĩa vụ phí có bộ lọc |
| GET | `/reports/payments` | BQT/NV; lịch sử giao dịch phân trang, lọc theo căn hộ/khoản thu/phương thức/trạng thái/thời gian |
| GET | `/reports/donations/summary` | BQT/NV; tổng nhận và số căn hộ tham gia theo đợt đóng góp |
| GET | `/reports/donations/{id}/payments` | BQT/NV; lịch sử đóng góp phân trang của một đợt |
| GET | `/me/financial-summary` | RESIDENT; tổng quan tài chính căn hộ hiện tại |
| GET | `/me/fee-obligations` | RESIDENT; danh sách nghĩa vụ căn hộ hiện tại (phân trang + lọc) |
| GET | `/me/payments` | RESIDENT; lịch sử thanh toán căn hộ hiện tại (phân trang + lọc) |
| GET | `/me/donations` | RESIDENT; lịch sử đóng góp căn hộ hiện tại (phân trang + lọc) |

**Chi tiết tham số & cấu trúc Response F07 (đã chốt cho UI `DashboardPage` / `ReportsPage`):**

1. **`GET /reports/dashboard`** (`BQT`, `NV`)
   - Query tùy chọn: `feePeriod` (`YYYY-MM`, lọc KPI phí bắt buộc theo kỳ nếu truyền).
   - `data`:
     ```json
     {
       "totalApartments": 96,
       "activeApartments": 92,
       "inactiveApartments": 4,
       "totalResidents": 312,
       "openCampaignCount": 2,
       "activeDonationCampaignCount": 1,
       "mandatorySummary": {
         "totalDue": 92800000,
         "totalCollected": 45900000,
         "outstanding": 46900000,
         "collectionRate": 49.46,
         "paidCount": 45,
         "unpaidCount": 37,
         "overdueCount": 10,
         "cancelledCount": 0
       },
       "donationTotalReceived": 15000000,
       "donationParticipantCount": 28,
       "byPeriod": [
         {
           "feePeriod": "2026-10",
           "campaignCount": 2,
           "totalDue": 92800000,
           "totalCollected": 45900000,
           "outstanding": 46900000,
           "collectionRate": 49.46
         }
       ],
       "recentCampaigns": [
         {
           "campaignId": "1",
           "campaignName": "Phí quản lý tháng 10/2026",
           "feeTypeId": "2",
           "feeTypeName": "Phí quản lý",
           "feePeriod": "2026-10",
           "dueDate": "2026-10-31",
           "status": "ACTIVE",
           "totalDue": 64400000,
           "totalCollected": 32200000,
           "outstanding": 32200000,
           "collectionRate": 50.00,
           "paidCount": 46,
           "unpaidCount": 46,
           "overdueCount": 0
         }
       ]
     }
     ```

2. **`GET /reports/mandatory-fees/summary`** (`BQT`, `NV`)
   - Query tùy chọn: `feePeriod` (`YYYY-MM`), `feeTypeId`, `campaignId`, `apartmentId`, `campaignStatus` (`DRAFT`, `ACTIVE`, `CLOSED`, `CANCELLED`).
   - `data`: gồm các trường tổng hợp (`totalDue`, `totalCollected`, `outstanding`, `collectionRate`, `paidCount`, `unpaidCount`, `overdueCount`, `cancelledCount`) và 3 danh sách chi tiết:
     - `byPeriod`: `[{ feePeriod, campaignCount, totalDue, totalCollected, outstanding, collectionRate }]` (sắp tăng dần theo `feePeriod`).
     - `byCampaign`: `[{ campaignId, campaignName, feeTypeId, feeTypeName, feePeriod, dueDate, status, totalDue, totalCollected, outstanding, collectionRate, paidCount, unpaidCount, overdueCount }]` (mới nhất trước).
     - `byApartment`: `[{ apartmentId, apartmentNumber, totalDue, totalCollected, outstanding, paidCount, unpaidCount, overdueCount }]` (sắp theo `apartmentNumber`).

3. **`GET /reports/mandatory-fees/obligations`** (`BQT`, `NV`)
   - Query tùy chọn: `feePeriod`, `feeTypeId`, `campaignId`, `apartmentId`, `paymentStatus` (`UNPAID`, `PAID`, `OVERDUE`, `CANCELLED`), `keyword` (tìm theo mã căn hộ / tên đợt thu / loại phí), `page=0`, `size=20` (tối đa `100`).
   - `data`: `PageResponse` (`items`, `page`, `size`, `totalElements`, `totalPages`); mỗi phần tử gồm `{ id, campaignId, campaignTitle, feeTypeId, feeTypeName, feePeriod, apartmentId, apartmentNumber, areaSnapshot, unitPriceSnapshot, amountDue, paidAmount, outstandingAmount, dueDate, paymentStatus, paidAt, createdAt }`.

4. **`GET /reports/payments`** (`BQT`, `NV`)
   - Query tùy chọn: `apartmentId`, `campaignId`, `feeTypeId`, `feePeriod`, `donationCampaignId`, `paymentType` (`MANDATORY` | `DONATION`), `paymentMethod` (`CASH` | `BANK_TRANSFER` | `QR`), `paymentStatus` (`CONFIRMED` | `REVERSED`), `fromDate` (`YYYY-MM-DD`), `toDate` (`YYYY-MM-DD`), `page=0`, `size=20`.
   - `data`: `PageResponse` các bản ghi `{ id, paymentType, obligationId, campaignId, feeTypeId, feeTypeName, feePeriod, donationCampaignId, campaignTitle, apartmentId, apartmentNumber, payerPersonId, amount, paymentMethod, paymentStatus, paymentSource, paidAt, recordedByAccountId, reversalReason, reversedByAccountId, reversedAt }`.

5. **`GET /reports/donations/summary`** và **`GET /reports/donations/{id}/payments`** (`BQT`, `NV`)
   - `/reports/donations/summary` lọc tùy chọn theo `status`, `donationCampaignId`; trả `{ campaignCount, totalTargetAmount, donationTotalReceived, donationParticipantCount, campaigns: [{ donationCampaignId, campaignName, status, startDate, endDate, targetAmount, donationTotalReceived, donationParticipantCount, progressPercent }] }`.
   - `/reports/donations/{id}/payments` lọc tùy chọn theo `apartmentId`, `paymentMethod`, `paymentStatus`, `fromDate`, `toDate`, `page`, `size`; trả `PageResponse` giao dịch của đợt đóng góp `{id}` (`404 DONATION_CAMPAIGN_NOT_FOUND` nếu đợt không tồn tại).

6. **Nhóm tự tra cứu cư dân (`/me/*` — chỉ `RESIDENT`)**
   - `GET /me/financial-summary`: trả `{ apartmentId, apartmentNumber, totalDue, totalCollected, outstanding, paidCount, unpaidCount, overdueCount, cancelledCount, donationTotalContributed, donationCampaignParticipatedCount }`. Nếu tài khoản cư dân chưa gắn căn hộ hiện tại, trả `apartmentId: null`, `apartmentNumber: null` và các số liệu `0`.
   - `GET /me/fee-obligations`: lọc tùy chọn `feePeriod`, `feeTypeId`, `paymentStatus`, `page`, `size`; trả `PageResponse` nghĩa vụ của căn hộ hiện tại.
   - `GET /me/payments`: lọc tùy chọn `paymentType`, `paymentMethod`, `paymentStatus`, `fromDate`, `toDate`, `page`, `size`; trả `PageResponse` thanh toán (cả phí bắt buộc và đóng góp) của căn hộ hiện tại.
   - `GET /me/donations`: lọc tùy chọn `donationCampaignId`, `paymentStatus`, `fromDate`, `toDate`, `page`, `size`; trả `PageResponse` lịch sử đóng góp của căn hộ hiện tại.
   - Nếu client cố gửi `apartmentId` khác căn hộ hiện tại của cư dân vào nhóm `/me/*`, trả `403 RESIDENT_APARTMENT_SCOPE_FORBIDDEN`.

Công thức và quy tắc bắt buộc:

- `totalDue`: tổng `amountDue` của nghĩa vụ không bị hủy thuộc campaign không bị hủy.
- `totalCollected`: tổng Payment `CONFIRMED` của các nghĩa vụ hợp lệ tương ứng; loại `REVERSED`.
- `outstanding = totalDue - totalCollected`.
- `collectionRate`: `ROUND(totalCollected * 100 / totalDue, 2)` (`0.00` nếu `totalDue = 0`).
- `OVERDUE` được suy diễn động khi nghĩa vụ đang `UNPAID` và `dueDate < ngày hiện tại` (không lưu cứng `OVERDUE` xuống DB).
- Donation: tổng Payment `CONFIRMED` theo `donationCampaignId`; loại `REVERSED`. Không có công nợ donation.
- `donationParticipantCount`: số `apartmentId` khác nhau có Payment donation `CONFIRMED` còn hiệu lực.
- Bản ghi bị hủy/đảo vẫn có thể xem trong lịch sử nhưng không cộng vào tổng hiện hành.
- Cư dân không truy cập báo cáo toàn chung cư. Không nhận `apartmentId` client để phân quyền; lấy từ F03.

### 4.5. F01 — Xác thực và quản lý tài khoản (Nguyên)

**F01 sở hữu:** `Account`. F01 liên kết `Account` với `Person` đã tồn tại (do F03 tạo), không tự tạo `Person`.

| Method | Endpoint | Quyền | Ghi chú |
|---|---|---|---|
| POST | `/auth/login` | Public | `{ username, password }` -> `{ token, tokenType, accountId, personId, username, role, fullName }` |
| POST | `/auth/logout` | BQT, NV, RESIDENT | Đưa JWT hiện tại vào blacklist |
| GET | `/auth/me` | BQT, NV, RESIDENT | Thông tin tài khoản đang đăng nhập |
| POST | `/auth/change-password` | BQT, NV, RESIDENT | Đổi mật khẩu của chính mình: `{ currentPassword, newPassword }` |
| POST | `/auth/forgot-password` | Công khai | Quên mật khẩu: `{ username }`. Luôn trả cùng thông báo (không lộ tài khoản có tồn tại); OTP 6 số gửi tới email hồ sơ, hiệu lực 10 phút |
| POST | `/auth/reset-password` | Công khai | Đặt lại bằng OTP: `{ username, otp, newPassword }`. Tối đa 5 lần nhập sai, mỗi OTP dùng một lần |
| GET | `/accounts` | Chỉ BQT | Danh sách tài khoản; lọc `keyword`, `role`, `isActive`; phân trang `page`, `size` |
| GET | `/accounts/{accountId}` | Chỉ BQT | Chi tiết tài khoản |
| POST | `/accounts` | Chỉ BQT | Tạo tài khoản: `{ personId, username, password, role }` |
| PATCH | `/accounts/{accountId}/status` | Chỉ BQT | Khóa/mở tài khoản: `{ isActive }` (không tự khóa mình hoặc BQT active cuối cùng) |
| PATCH | `/accounts/{accountId}/role` | Chỉ BQT | Gán vai trò: `{ role }` (không tự đổi vai trò mình hoặc hạ BQT active cuối cùng) |

### 4.6. F08 — Thông báo và cài đặt nhắc phí (Nguyên)

**F08 sở hữu:** `Notification`, `NotificationSetting`.

| Method | Endpoint | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/notifications` | BQT/NV xem toàn bộ (lọc `accountId`, `notificationType`, `isRead`, `keyword`); RESIDENT chỉ xem thông báo gửi đến mình | Phân trang `page`, `size` |
| GET | `/notifications/unread-count` | BQT, NV, RESIDENT | `{ unreadCount }` của tài khoản đang đăng nhập |
| GET | `/notifications/{notificationId}` | BQT/NV; RESIDENT chỉ thông báo của mình | Chi tiết thông báo |
| POST | `/notifications` | BQT/NV | Gửi thông báo: `{ title, content, notificationType, targetMode: "ALL_RESIDENTS" \| "APARTMENTS" \| "ACCOUNTS", apartmentIds?, accountIds?, obligationId? }` |
| POST | `/notifications/{notificationId}/read` | Chủ sở hữu thông báo | Đánh dấu đã đọc 1 thông báo (`read_at >= sent_at`) |
| POST | `/notifications/read-all` | BQT, NV, RESIDENT | Đánh dấu tất cả thông báo chưa đọc của mình là đã đọc |
| DELETE | `/notifications/{notificationId}` | Chỉ BQT | Xóa thông báo; NV bị từ chối `403` |
| GET | `/notification-settings` | BQT/NV | Cấu hình nhắc phí `GLOBAL` (trả mặc định nếu chưa có bản ghi DB) |
| PUT | `/notification-settings` | Chỉ BQT | Cập nhật `{ daysBeforeDue, firstReminderAfterDue, reminderInterval, maxReminders, isEnabled }` |
| POST | `/notifications/send-fee-reminders` | BQT/NV | Gửi nhắc phí cho nghĩa vụ `UNPAID`/`OVERDUE` thỏa cấu hình hiện tại |

### 4.7. F09 — Khiếu nại (Tuấn)

| Method | Endpoint | Quyền / mô tả |
|---|---|---|
| POST | `/complaints` | RESIDENT; body `{ title (≤200), content (≤5000) }`; trạng thái đầu `NEW`; trả `201` |
| GET | `/complaints?status=&keyword=&page=&size=` | BQT/NV xem tất cả; RESIDENT chỉ xem của mình; mới nhất trước |
| GET | `/complaints/{id}` | Như trên; cư dân xem của người khác nhận `404` |
| PATCH | `/complaints/{id}` | BQT/NV; body `{ status: IN_PROGRESS \| RESOLVED, responseContent? (≤5000) }` |

- Response: `complaintId, title, content, status, createdByName, responseContent, respondedByName, respondedAt, createdAt, updatedAt`.
- Không quay lại `NEW` (`422 INVALID_COMPLAINT_STATUS`). Đóng `RESOLVED` phải có phản hồi (`422 COMPLAINT_RESPONSE_REQUIRED`). Đã `RESOLVED` thì không sửa được (`409 COMPLAINT_ALREADY_RESOLVED`).
- Một khiếu nại chỉ có một phản hồi; gửi phản hồi mới sẽ thay phản hồi cũ. Không có API xóa.

## 5. Sở hữu dữ liệu và service nội bộ

| Chủ sở hữu | Bảng | Module được phép ghi |
|---|---|---|
| F03 — Thành | `Apartment`, `Person`, `Household`, `HouseholdPerson`, `HouseholdApartment`, `ResidenceChange`, `ResidentChangeRequest` | F03 |
| F05 — Long | `FeeType`, `CollectionCampaign`, `FeeObligation`, `DonationCampaign`, `FeeObligationHistory` | F05 |
| F06 — Tuấn | `Payment`, `PaymentRequest`, `BankTransaction` | F06 |
| F01 — Nguyên | `Account` | F01 |
| F08 — Nguyên | `Notification`, `NotificationSetting` | F08 |
| F07 — Long | Không sở hữu bảng nghiệp vụ; chỉ query | Read-only |

Service nội bộ tối thiểu:

- F03 cung cấp `ApartmentQueryService` như mục 4.1.
- F05 cung cấp `FeeObligationQueryService.getPayableObligation(id)` và service cập nhật trạng thái nghĩa vụ khi F06 xác nhận/đảo thanh toán. F06 không tự sửa Entity `FeeObligation`.
- F06 cung cấp query Payment hiệu lực cho F07; F07 không tự sửa dữ liệu thanh toán.
- Account do F01 sở hữu; các module lấy `accountId`, `personId`, `role` từ `CurrentUser`/Security Principal, không tự đọc JWT hoặc tạo Account.

## 6. Lỗi nghiệp vụ chuẩn

| Code | HTTP | Khi dùng |
|---|---:|---|
| `DUPLICATE_FEE_CAMPAIGN` | 409 | Trùng fee type + kỳ thu |
| `APARTMENT_NOT_ACTIVE` | 422 | Căn hộ không hoạt động |
| `OBLIGATION_ALREADY_PAID` | 409 | Nghĩa vụ đã có thanh toán hiệu lực |
| `OBLIGATION_CANCELLED` | 409 | Nghĩa vụ đã hủy |
| `PAYMENT_AMOUNT_MISMATCH` | 422 | Số tiền không bằng amount due |
| `PAYMENT_REQUEST_EXPIRED` | 409 | QR hết hạn |
| `PAYMENT_REFERENCE_NOT_MATCHED` | 422 | Không tìm được request khớp duy nhất |
| `DUPLICATE_BANK_TRANSACTION` | 409/idempotent | Webhook external ID đã xử lý |
| `RESIDENT_APARTMENT_SCOPE_FORBIDDEN` | 403 | Cư dân truy cập ngoài căn hộ hiện tại |
| `USERNAME_ALREADY_EXISTS` | 409 | Tên đăng nhập đã tồn tại |
| `PERSON_ALREADY_HAS_ACCOUNT` | 409 | Hồ sơ cư dân đã được gắn tài khoản |
| `CANNOT_LOCK_SELF` / `CANNOT_CHANGE_OWN_ROLE` | 422 | BQT không được tự khóa hoặc tự hạ vai trò chính mình |
| `LAST_ACTIVE_BQT` | 422 | Không thể khóa hoặc hạ vai trò BQT hoạt động cuối cùng |
| `NO_TARGET_RECIPIENTS` | 422 | Không tìm thấy tài khoản người nhận đang hoạt động |

## 7. Checklist tích hợp tối thiểu

- [ ] F03 trả căn hộ active gồm cả căn hộ trống; loại căn hộ inactive.
- [ ] F05 preview và tạo nghĩa vụ có snapshot đúng; không sinh trùng campaign/nghĩa vụ.
- [ ] F05 tạo DonationCampaign không sinh FeeObligation.
- [ ] F06 ghi nhận phí đủ tiền: một Payment và obligation `PAID`; thanh toán thiếu/thừa/lần hai bị từ chối.
- [ ] F06 QR chưa có webhook thì chưa có Payment.
- [ ] Webhook khớp tạo đúng một Payment; webhook lặp không tạo bản ghi thứ hai.
- [ ] Webhook sai reference/amount/account hoặc chiều OUT không tạo Payment.
- [ ] F06 đảo payment giữ lịch sử và cập nhật lại obligation.
- [ ] F07 loại Payment `REVERSED` khỏi tổng thu và không coi donation là công nợ.
- [ ] Cư dân A không thể xem dữ liệu căn hộ B hoặc báo cáo toàn chung cư.

## 8. Baseline cần nhớ

- Database: `BlueMoonV1_schema_revised_5.sql`.
- ERD: ERD đã được nhóm chốt.
- Requirement: BlueMoon SRS v1.1 và file phân chia công việc.
- Nếu tài liệu mâu thuẫn: ưu tiên quyết định nghiệp vụ đã chốt trong SRS/nhóm; schema là baseline triển khai hiện tại. Nếu cần đổi schema, phải tạo migration và cập nhật file này trước khi code tiếp.

> **Schema r5:** `LoginResponse` có thêm `mustChangePassword` (đăng nhập lần đầu phải tự đổi mật khẩu); BQT/NV không đặt lại mật khẩu của cư dân. `FeeObligation` gắn `householdId` (hộ đang ở căn hộ trong kỳ thu). DB cũ chạy `database/migrations/r3_to_r5.sql`.
