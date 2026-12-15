# SportBooking

Hệ thống website đặt sân thể thao trực tuyến (Bóng đá, Cầu lông, Tennis, Pickleball...) hỗ trợ tra cứu lịch trống theo thời gian thực, đặt nhiều khung giờ, giữ chỗ 1 giờ (`HOLD`), thanh toán cọc 20% hoặc 100%, quản lý vận hành cơ sở cho chủ sân và kiểm duyệt hệ thống.

---

## Công nghệ & Phiên bản sử dụng

### Yêu cầu môi trường
| Công cụ | Phiên bản yêu cầu |
| :--- | :--- |
| **JDK (Java)** | `21` |
| **Node.js** | `>= 20.x` |
| **npm** | `>= 10.x` |
| **MongoDB** | `>= 7.0` (MongoDB Community Server hoặc MongoDB Atlas) |
| **MongoDB Shell / GUI** | `mongosh` / MongoDB Compass |

### Backend (`backend/`)
| Thư viện / Framework | Phiên bản | Mô tả |
| :--- | :--- | :--- |
| **Spring Boot** | `4.1.2` | RESTful Web API (`spring-boot-starter-webmvc`) |
| **Spring Data MongoDB** | `4.1.2` | Kết nối và truy vấn dữ liệu MongoDB |
| **Spring Security Crypto** | `7.0.3` | Mã hóa mật khẩu người dùng (`BCrypt`) |
| **JWT Authentication** | HMAC-SHA256 | Access Token (`15 phút`) & Refresh Token Rotation (`7 ngày`, HttpOnly Cookie) |
| **SpringDoc OpenAPI UI** | `3.2.0` | Tài liệu và giao diện thử nghiệm API (Swagger UI) |
| **Lombok** | Theo Spring Boot `4.1.2` | Tự động sinh boilerplate code cho Model / DTO |

### Frontend (`frontend/`)
| Thư viện / Công cụ | Phiên bản | Mô tả |
| :--- | :--- | :--- |
| **React / React DOM** | `^19.3.1` | Xây dựng giao diện người dùng (SPA) |
| **Vite** | `^8.3.5` | Dev server (`Port 5173`), bundler & API Proxy |
| **@vitejs/plugin-react** | `^6.1.2` | Plugin biên dịch React cho Vite |
| **React Router DOM** | `^7.18.2` | Định tuyến client-side và phân quyền đường dẫn |
| **Lucide React** | `^1.34.0` | Bộ biểu tượng giao diện |
| **ESLint** | `^10.13.0` | Kiểm tra cú pháp và quy chuẩn mã nguồn |

---

## Cấu trúc thư mục

```text
sportbooking-nosql/
├── backend/                                # Máy chủ RESTful API (Spring Boot - Port 8081)
│   ├── src/main/java/com/example/backend/  # Source code Java (config, controllers, services, models...)
│   ├── src/main/resources/application.yaml # Cấu hình cổng, kết nối MongoDB, JWT, upload file
│   └── pom.xml                             # Cấu hình Maven
├── frontend/                               # Giao diện người dùng (React + Vite - Port 5173)
│   ├── public/uploads/                     # Thư mục lưu trữ ảnh tải lên
│   ├── src/                                # Source code React (pages, layouts, components, services...)
│   ├── vite.config.js                      # Cấu hình cổng 5173 và proxy /api -> localhost:8081
│   └── package.json                        # Cấu hình dependencies & scripts
└── HuongdantaoDB.md                        # Script tạo Collections, Indexes và dữ liệu mẫu MongoDB
```

---

## Hướng dẫn cài đặt

### 1. Clone dự án

```bash
git clone https://github.com/NL-Nhat/sportbooking-nosql.git
cd sportbooking-nosql
```

### 2. Thiết lập Cơ sở dữ liệu (MongoDB)

1. Khởi động dịch vụ **MongoDB** tại `mongodb://localhost:27017` (hoặc chuẩn bị chuỗi kết nối **MongoDB Atlas**).
2. Mở terminal, truy cập `mongosh` và tạo cơ sở dữ liệu `sportbooking_db` cùng 16 collections:

```javascript
mongosh
use sportbooking_db

db.createCollection("users");
db.createCollection("auth_sessions");
db.createCollection("owner_applications");
db.createCollection("sports_categories");
db.createCollection("facilities");
db.createCollection("courts");
db.createCollection("operating_hours");
db.createCollection("price_rules");
db.createCollection("blocked_slots");
db.createCollection("bookings");
db.createCollection("booking_slots");
db.createCollection("payments");
db.createCollection("reviews");
db.createCollection("favorites");
db.createCollection("notifications");
db.createCollection("complaints");
```

3. **Khởi tạo Indexes:**  
   Do ứng dụng cấu hình `auto-index-creation: false` để quản lý chặt chẽ các chỉ mục đặc thù (`Partial Unique Index`, `TTL Index`, `2dsphere`), hãy chạy toàn bộ câu lệnh `createIndex(...)` trong file [`HuongdantaoDB.md`](./HuongdantaoDB.md) (mục *Tạo các Index*).
4. *(Tùy chọn)* Nạp dữ liệu mẫu từ script trong [`HuongdantaoDB.md`](./HuongdantaoDB.md) hoặc import các file `.json` qua **MongoDB Compass** vào database `sportbooking_db`.

### 3. Cấu hình và Khởi chạy Backend

Cấu hình mặc định được đặt tại `backend/src/main/resources/application.yaml`. Có thể giữ nguyên để chạy Local hoặc ghi đè thông qua biến môi trường:

| Biến môi trường | Giá trị mặc định | Mô tả |
| :--- | :--- | :--- |
| `MONGODB_URI` | `mongodb://localhost:27017/sportbooking_db` | URI kết nối đến MongoDB |
| `MONGODB_DATABASE` | `sportbooking_db` | Tên database |
| `JWT_SECRET` | Chuỗi khóa mặc định (`>= 32 bytes`) | Khóa bí mật ký JWT |

 Di chuyển vào thư mục `backend` và khởi chạy server:

- **Windows (PowerShell / CMD):**
  ```powershell
  cd backend
  .\mvnw.cmd spring-boot:run
  ```
- **macOS / Linux:**
  ```bash
  cd backend
  ./mvnw spring-boot:run
  ```

Sau khi khởi động thành công, Backend hoạt động tại:
- **API Base URL:** `http://localhost:8081/api/v1`
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`

### 4. Cài đặt và Khởi chạy Frontend

Mở một cửa sổ terminal mới, di chuyển vào thư mục `frontend`:

```bash
cd frontend
npm install
npm run dev
```

Frontend chạy tại địa chỉ **`http://localhost:5173`** (mọi request `/api` được Vite tự động proxy sang `http://localhost:8081`).

Một số lệnh hữu ích khác tại `frontend/`:
```bash
npm run build     # Đóng gói bản production vào thư mục dist/
npm run preview   # Xem trước bản build production
npm run lint      # Kiểm tra lỗi cú pháp với ESLint
```

---

## Hướng dẫn sử dụng

### 1. Người dùng chưa đăng nhập (`GUEST`)
- Truy cập `http://localhost:5173` để xem danh mục môn thể thao và các cơ sở đang hoạt động.
- Tìm kiếm, lọc cơ sở và sân theo từ khóa, môn thể thao, khu vực, tiện ích, khoảng giá (`/facilities`, `/search`, `/courts`).
- Chọn ngày bất kỳ tại trang chi tiết sân (`/courts/:id`) để xem khung giờ trống thực tế và đơn giá theo từng ca.
- Đăng ký tài khoản mới (`/register`) hoặc đăng nhập (`/login`).

### 2. Khách hàng đặt sân (`CUSTOMER`)
- **Đặt sân:** Chọn một hoặc nhiều khung giờ trống trên cùng một sân → xác nhận thông tin tại `/checkout/:courtId` → hệ thống tạo đơn giữ chỗ tạm thời trong **60 phút** (`HOLD`).
- **Thanh toán:** Tại `/payment/:bookingId`, chọn **Đặt cọc 20%** hoặc **Thanh toán 100%** trong thời gian giữ chỗ để xác nhận lịch đặt (`CONFIRMED`).
- **Quản lý lịch đặt (`/account/bookings`):** Theo dõi trạng thái đơn, thanh toán 80% còn lại hoặc hủy đơn (hủy trước giờ chơi tối thiểu **24 giờ** sẽ được hoàn tiền và mở lại khung giờ sân).
- **Tiện ích tài khoản:** Đánh giá sân sau khi hoàn thành buổi chơi (`/account/reviews`), gửi khiếu nại (`/account/complaints`), lưu sân yêu thích (`/account/favorites`), cập nhật hồ sơ/mật khẩu (`/account/profile`) và gửi hồ sơ đăng ký làm Chủ sân (`/account/owner-application`).

### 3. Chủ sân (`OWNER`)
Truy cập bảng điều khiển chủ sân tại `/owner`:
- **Cơ sở thể thao (`/owner/facilities`):** Thêm mới, chỉnh sửa thông tin, địa chỉ, tọa độ và hình ảnh cơ sở (cơ sở mới tạo sẽ ở trạng thái `PENDING` chờ Quản trị viên duyệt sang `APPROVED`).
- **Sân & Khung giờ hoạt động (`/owner/courts`):** Tạo sân con và cấu hình danh sách khung giờ cho thuê lặp lại hằng ngày (`timeSlots`).
- **Bảng giá động (`/owner/pricing`):** Thiết lập giá theo khoảng giờ, các thứ trong tuần (`daysOfWeek`) hoặc ngày cụ thể (`specificDates`).
- **Chặn lịch bảo trì (`/owner/blocked-slots`):** Khóa và mở khóa các khoảng thời gian không nhận khách.
- **Vận hành đơn đặt & Doanh thu (`/owner/bookings`, `/owner/calendar`, `/owner/revenue`):** Theo dõi lịch biểu trực quan theo ngày, xác nhận thu 80% tiền còn lại tại sân, đánh dấu hoàn thành đơn, xem báo cáo doanh thu và phản hồi đánh giá/khiếu nại của khách.

### 4. Quản trị viên (`ADMIN`)
Truy cập trang quản trị tại `/admin`:
- **Danh mục thể thao (`/admin/categories`):** Thêm, sửa, ẩn/hiện các môn thể thao.
- **Duyệt hồ sơ Chủ sân (`/admin/owner-applications`):** Xét duyệt hoặc từ chối yêu cầu đăng ký làm Chủ sân của người dùng.
- **Duyệt cơ sở mới (`/admin/facilities`):** Phê duyệt các cơ sở `PENDING` sang `APPROVED` để hiển thị công khai.
- **Người dùng & Kiểm duyệt (`/admin/users`, `/admin/reviews`, `/admin/complaints`):** Khóa/mở khóa tài khoản, ẩn/hiện đánh giá vi phạm và giải quyết khiếu nại.

### 5. Cấp quyền tài khoản khi chạy môi trường mới

Khi chạy trên database trống, tài khoản tạo qua `/register` mặc định có quyền `CUSTOMER`. Để cấp quyền `ADMIN` hoặc `OWNER` phục vụ quản trị/kiểm thử, chạy lệnh sau trong `mongosh`:

```javascript
use sportbooking_db

// Cấp quyền Quản trị viên (ADMIN)
db.users.updateOne(
  { email: "admin@sportbooking.com" },
  { $set: { roles: ["ADMIN"] } }
);

// Cấp quyền Chủ sân (OWNER)
db.users.updateOne(
  { email: "owner@gmail.com" },
  { $set: { roles: ["CUSTOMER", "OWNER"], ownerStatus: "APPROVED" } }
);
```
