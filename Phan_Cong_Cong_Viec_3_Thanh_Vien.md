# PHÂN CÔNG CÔNG VIỆC CHO 3 THÀNH VIÊN — DỰ ÁN SPORTBOOKING

**Dự án:** Hệ thống Đặt sân Thể thao Trực tuyến (SportBooking)  
**Nguyên tắc phân chia & cân bằng khối lượng công việc:**
- **Thành viên 1:** Phụ trách phân hệ **Khách vãng lai (`GUEST`) & Khách hàng đặt sân (`CUSTOMER`)**.
- **Thành viên 2:** Phụ trách phân hệ **Chủ sân (`OWNER`)**.
- **Thành viên 3:** Phụ trách phân hệ **Quản trị viên (`ADMIN`)**. Vì các chức năng thuần của Admin ít hơn so với Khách hàng và Chủ sân, **Thành viên 3 nhận thêm các chức năng độc lập / liên kết** từ Thành viên 1 và Thành viên 2 để 3 người có khối lượng công việc cân bằng nhau:
  1. *Quản lý Hồ sơ cá nhân, Upload Avatar, Đổi mật khẩu & Quên mật khẩu* (dùng chung toàn hệ thống).
  2. *Khách hàng gửi Hồ sơ đăng ký trở thành Chủ sân* (liên kết trực tiếp với chức năng Admin duyệt hồ sơ Chủ sân).
  3. *Hệ thống Thông báo (`notifications`) & Chuông thông báo trên Header*.
  4. *Quản lý Danh sách Cơ sở / Sân Yêu thích (`favorites`)*.

---

# 1. THÀNH VIÊN 1 — KHÁCH VÃNG LAI & KHÁCH HÀNG ĐẶT SÂN (`GUEST` & `CUSTOMER`)

### A. Danh sách các chức năng chính cần làm trước (Theo thứ tự từ trên xuống)
- **Bước 1:** Xem Trang chủ, Danh sách & Chi tiết Cơ sở thể thao (Khách vãng lai).
- **Bước 2:** Tìm kiếm, Lọc Sân đa tiêu chí & Xem thông tin Chi tiết Sân (Khách vãng lai).
- **Bước 3:** Kiểm tra & Hiển thị Bảng Khung giờ trống của Sân theo Ngày (Khách vãng lai / Khách hàng).
- **Bước 4:** Chọn nhiều khung giờ, Nhập thông tin liên hệ & Tạo đơn Giữ chỗ 1 giờ — `HOLD` (Khách hàng).
- **Bước 5:** Thanh toán 100% hoặc Đặt cọc 20% & Xác nhận Đơn đặt sân — `CONFIRMED` (Khách hàng).
- **Bước 6:** Xem Lịch sử Đặt sân, Thanh toán nốt 80% & Hủy lịch theo Quy tắc hoàn tiền 24h (Khách hàng).
- **Bước 7:** Tự động Giải phóng Chỗ giữ quá hạn 1 giờ — `HOLD -> EXPIRED` (Hệ thống).
- **Bước 8:** Viết Đánh giá Sân sau khi hoàn thành buổi chơi & Xem Đánh giá (Khách hàng).
- **Bước 9:** Gửi Khiếu nại về Đơn đặt sân & Theo dõi tiến độ Khiếu nại (Khách hàng).

---

### B. Danh sách các chức năng nhỏ chi tiết (Theo đúng thứ tự thực hiện)

- 
- **Bước 1: Trang chủ, Danh sách & Chi tiết Cơ sở thể thao (`facilities`, `sports_categories`, `courts`)**
  - [x] Sử dụng API lấy danh sách môn thể thao đang hoạt động (`GET /api/v1/categories`, lọc `status = "ACTIVE"`) để hiển thị ở Trang chủ và thanh bộ lọc.
  - [x] Làm API lấy danh sách cơ sở thể thao công khai (`GET /api/v1/facilities`, lọc `status = "APPROVED"`): hỗ trợ tìm kiếm theo tên/địa chỉ, lọc theo quận/huyện (`district`), môn thể thao (`categoryId`), tiện ích (`amenity`), sắp xếp theo điểm đánh giá (`avgRating`) và phân trang.
  - [x] Làm API xem chi tiết một cơ sở thể thao (`GET /api/v1/facilities/{id}`): trả về thông tin cơ sở, danh sách ảnh, tiện ích, tọa độ bản đồ và danh sách các sân con (`courts` có trạng thái `AVAILABLE` và danh mục môn thể thao đang `ACTIVE`) thuộc cơ sở đó.
  - [x] Kết nối giao diện Trang chủ (`/` — `HomePage.jsx`), Danh sách cơ sở (`/facilities` — `FacilityListPage.jsx`) và Chi tiết cơ sở (`/facilities/:id` — `FacilityDetailPage.jsx`) với API thật, loại bỏ việc sử dụng dữ liệu mock tại các trang này.
  - [x] Bổ sung hiển thị số lượng sân đang hoạt động, giá thuê tham khảo và khung giờ hoạt động tổng quát từ MongoDB.
  - [x] Bổ sung xử lý trạng thái tải dữ liệu, lỗi API và trường hợp không có kết quả.
  - [x] Tích hợp với API yêu thích có sẵn, giữ nguyên chức năng của Thành viên 3.
  - [x] Bổ sung 8 trường hợp kiểm thử đơn vị trong `PublicFacilityServiceTest.java`.
  - [x] Kiểm tra đóng gói Frontend bằng `npm run build` thành công.

  **Ghi chú:**
  - Sử dụng trạng thái `APPROVED` cho cơ sở và `AVAILABLE` cho sân theo cấu trúc Model hiện tại của dự án.
  - Giá thuê hiển thị là giá tham khảo; giá chính xác theo từng khung giờ sẽ được xử lý tại Bước 3.
  - Chức năng tìm kiếm và chi tiết sân sẽ tiếp tục được tích hợp tại Bước 2.
  - Danh sách đánh giá sẽ được tích hợp tại Bước 8.
  - Không thay đổi cấu trúc Database, Model, Repository và các chức năng thuộc phân hệ OWNER, ADMIN.


- **Bước 2: Tìm kiếm, Lọc Sân đa tiêu chí & Xem Chi tiết Sân (`courts`, `operating_hours`, `price_rules`)**
  - [x] Làm API tìm kiếm và lọc sân thể thao (`GET /api/v1/courts`): lọc theo từ khóa (`keyword`), môn thể thao (`categoryId` / `sportCode`), cơ sở (`facilityId`), quận/huyện (`district`), khoảng giá (`minPrice`, `maxPrice`), không gian sân (`indoor`), sắp xếp và phân trang.
  - [x] Sử dụng MongoDB Aggregation Pipeline với `$lookup`, `$match`, `$sort`, `$facet` để tìm kiếm, liên kết dữ liệu và phân trang trực tiếp tại MongoDB.
  - [x] Làm API xem thông tin chi tiết một sân (`GET /api/v1/courts/{id}`): trả về thông tin sân (`name`, `description`, `attributes`, `capacity`, `images`), thông tin cơ sở, cấu hình khung giờ hoạt động (`operating_hours`) và bảng giá (`price_rules`).
  - [x] Chỉ công khai các sân có trạng thái `AVAILABLE`, thuộc cơ sở `APPROVED` và danh mục môn thể thao `ACTIVE`.
  - [x] Kết nối giao diện Tìm kiếm sân (`/search` — `SearchPage.jsx`) với API thật, hỗ trợ tìm kiếm, lọc đa tiêu chí, sắp xếp và phân trang.
  - [x] Kết nối giao diện Danh sách sân theo môn (`/courts`, `/sports/:code` — `CategoryCourtsPage.jsx`) với API thật.
  - [x] Kết nối phần thông tin sân trên trang Chi tiết sân (`/courts/:id` — `CourtDetailPage.jsx`) với API thật, hiển thị hình ảnh, thuộc tính sân, giờ hoạt động, bảng giá và tiện ích cơ sở.
  - [x] Loại bỏ việc sử dụng mock service trong ba trang tìm kiếm, danh sách theo môn và chi tiết sân.
  - [x] Giữ nguyên và sử dụng lại API yêu thích của Thành viên 3.
  - [x] Hoàn thiện luồng điều hướng từ trang chủ, danh sách sân, danh mục môn thể thao và trang tìm kiếm đến trang chi tiết sân.
  - [x] Đồng bộ bộ lọc với URL, giữ thông tin ngày giờ mong muốn khi chuyển từ trang tìm kiếm sang chi tiết sân.
  - [x] Bổ sung xử lý trạng thái loading, empty, error và chức năng thử lại khi gọi API thất bại.
  - [x] Đồng bộ giao diện thẻ sân và căn chỉnh nút Xem chi tiết ngang hàng với giá thuê.
  - [x] Bổ sung 10 unit test trong `PublicCourtServiceTest.java`.
  - [x] Bổ sung 8 unit test trong `PublicCourtDetailServiceTest.java`.

  **Ghi chú:**
  - Giá thuê hiển thị là giá tham khảo, giá chính xác theo từng khung giờ sẽ được xử lý tại Bước 3.
  - Giờ hoạt động hiển thị là cấu hình mở cửa của sân, chưa phải lịch sân còn trống.
  - Chức năng kiểm tra lịch trống sẽ được thực hiện tại Bước 3.
  - Chức năng đặt sân sẽ được thực hiện tại Bước 4.
  - Danh sách đánh giá thực tế sẽ được tích hợp tại Bước 8.
  - Không thay đổi cấu trúc Database, Model, Repository, CSS dùng chung và mã nguồn thuộc phân hệ OWNER, ADMIN.




- **Bước 3: Kiểm tra & Hiển thị Bảng Khung giờ trống của Sân theo Ngày (`booking_slots`, `blocked_slots`)**
  - [x] Làm API lấy trạng thái các khung giờ của sân theo ngày (`GET /api/v1/courts/{courtId}/availability?date=yyyy-MM-dd`).
    - Đọc danh sách `timeSlots` mẫu trong ngày từ collection `operating_hours` của `courtId`.
    - Kiểm tra hiệu lực của lịch hoạt động và tính hợp lệ của các khung giờ.
    - Đối chiếu từng khung giờ với `blocked_slots` và `booking_slots`.
    - Kiểm tra trạng thái `HOLD`, `BOOKED` và bỏ qua các slot HOLD đã hết hạn.
    - Không cho đặt các khung giờ đã bắt đầu hoặc đã qua.
    - Tính đơn giá từng khung giờ theo `price_rules` của sân trong ngày đã chọn.
    - Ưu tiên quy tắc giá theo ngày cụ thể, sau đó theo priority và ID.
    - Không cho đặt khung giờ chưa có quy tắc giá phù hợp.
    - Trả về danh sách slot gồm: `startTime`, `endTime`, `startAt`, `endAt`, `slotLabel`, `price`, và `availabilityStatus` (`AVAILABLE`, `HOLD`, `BOOKED`, `BLOCKED`).
    - Xử lý thời gian theo múi giờ `Asia/Ho_Chi_Minh`.
  - [x] Bổ sung `PublicCourtAvailabilityService.java` để xử lý nghiệp vụ kiểm tra lịch sân.
  - [x] Bổ sung `PublicCourtAvailabilityController.java` để cung cấp API công khai cho khách vãng lai và khách hàng.
  - [x] Bổ sung phương thức `getAvailability()` trong `publicCourtService.js`.
  - [x] Kết nối bảng chọn ngày và chọn nhiều khung giờ trống trên trang Chi tiết sân (`/courts/:id` — `CourtDetailPage.jsx`) với API thật.
  - [x] Phân biệt các trạng thái khung giờ bằng màu sắc và nội dung hiển thị.
  - [x] Cho phép chọn, bỏ chọn nhiều khung giờ còn trống.
  - [x] Tự động tính tổng tiền dự kiến dựa trên giá Backend trả về.
  - [x] Hiển thị danh sách khung giờ đã chọn trong phần thông tin đặt sân.
  - [x] Xóa lựa chọn cũ khi thay đổi ngày hoặc làm mới lịch sân.
  - [x] Xử lý trạng thái loading, empty, error và thử lại khi tải lịch thất bại.
  - [x] Ngăn kết quả API của ngày cũ ghi đè dữ liệu ngày mới.
  - [x] Giữ thông tin ngày giờ mong muốn từ trang tìm kiếm.
  - [x] Bổ sung 20 unit test trong `PublicCourtAvailabilityServiceTest.java`.

  **Ghi chú:**
  - Mỗi phần tử trong `operating_hours.timeSlots` là một khung giờ cho thuê theo cấu hình hiện tại.
  - Việc lựa chọn khung giờ chưa tạo booking hoặc giữ chỗ trong Database.
  - Lịch trống và tổng tiền chỉ phản ánh dữ liệu tại thời điểm kiểm tra.
  - Backend sẽ kiểm tra lại lịch trống và giá khi tạo booking tại Bước 4.
  - Cần thống nhất quy tắc tính giá với phân hệ OWNER trước khi tích hợp đặt sân.
  - Chức năng tạo đơn đặt sân và Checkout sẽ được tích hợp tại Bước 4.
  - Kiểm thử giao diện với trạng thái BOOKED và HOLD sẽ được thực hiện lại khi có dữ liệu đặt sân thực tế.
  - Không thay đổi cấu trúc Database, Model, Repository, CSS dùng chung hoặc mã nguồn thuộc phân hệ OWNER, ADMIN.




- **Bước 4: Chọn nhiều khung giờ, Nhập thông tin & Tạo đơn Giữ chỗ 1 giờ — `HOLD` (`bookings`, `booking_slots`)**
  - [x] Kết nối nút Tiến hành đặt sân trên trang chi tiết sân với trang Checkout (`/checkout/:courtId`).
  - [x] Kiểm tra quyền truy cập của tài khoản CUSTOMER.
  - [x] Chuyển hướng khách chưa đăng nhập đến Login và giữ thông tin đặt sân.
  - [x] Truyền ngày đặt và danh sách ID các khung giờ đã chọn sang Checkout.
  - [x] Khôi phục các khung giờ còn hợp lệ khi quay lại trang chi tiết sân.
  - [x] Kết nối Checkout với API chi tiết sân và API availability.
  - [x] Tự động điền họ tên, số điện thoại và email từ tài khoản đang đăng nhập.
  - [x] Bổ sung kiểm tra dữ liệu thông tin cá nhân và ghi chú.
  - [x] Hiển thị danh sách khung giờ, tổng tiền và tiền cọc dự kiến 20%.
  - [x] Xây dựng API tạo đơn đặt sân và khóa giữ chỗ 1 giờ (`POST /api/v1/bookings`):
    - Xác thực tài khoản và lấy customerId từ Backend.
    - Kiểm tra tính hợp lệ của sân, ngày đặt và danh sách khung giờ.
    - Kiểm tra lại lịch trống và tính giá từ price_rules.
    - Tính tổng tiền (`priceDetails.originalAmount`) và tiền cọc 20%.
    - Tạo booking với bookingCode duy nhất, status = "PENDING_PAYMENT", paymentStatus = "UNPAID".
    - Thiết lập paidAmount = 0 và remainingAmount bằng tổng tiền.
    - Thiết lập holdExpiresAt bằng thời điểm tạo đơn cộng 3600 giây.
    - Tạo các booking_slots với status = "HOLD" và expiresAt = holdExpiresAt.
    - Sử dụng MongoDB Transaction để lưu booking và toàn bộ booking_slots.
    - Sử dụng Unique Partial Index chống đặt trùng khung giờ.
    - Xử lý giải phóng slot HOLD hết hạn khi đặt lại.
    - Sử dụng Idempotency-Key để xử lý yêu cầu gửi lặp.
    - Trả về HTTP 409 khi khung giờ không còn khả dụng.
    - Từ chối tạo đơn nếu Database không đáp ứng điều kiện transaction hoặc index.
  - [x] Xây dựng API lấy chi tiết booking (`GET /api/v1/bookings/{bookingId}`), kiểm tra quyền sở hữu đơn của khách hàng.
  - [x] Tạo CustomerBookingService.java để xử lý kiểm tra và tính tiền.
  - [x] Tạo CustomerBookingReservationService.java để xử lý transaction, giữ chỗ và xem đơn.
  - [x] Tạo CustomerBookingController.java và CreateCustomerBookingRequest.java.
  - [x] Tạo customerBookingService.js để kết nối Frontend với API thật.
  - [x] Kết nối nút Đến thanh toán trên CheckoutPage.jsx với API tạo booking.
  - [x] Xử lý chống gửi nhiều yêu cầu đồng thời trên cùng giao diện.
  - [x] Lưu yêu cầu chưa xác nhận trong sessionStorage để gửi lại với cùng Idempotency-Key.
  - [x] Chuyển sang trang `/payment/:bookingId` sau khi tạo booking thành công.
  - [x] Kết nối PaymentPage.jsx với dữ liệu booking thật, loại bỏ Mock Service khỏi trang.
  - [x] Hiển thị mã đơn, danh sách khung giờ, tổng tiền, tiền cọc và trạng thái thanh toán.
  - [x] Hiển thị đồng hồ đếm ngược thời hạn giữ chỗ.
  - [x] Xử lý trạng thái loading, error và thử lại khi tải thông tin thất bại.
  - [x] Bổ sung 14 unit test trong CustomerBookingServiceTest.java.
  - [x] Bổ sung 11 unit test trong CustomerBookingReservationServiceTest.java.
  - [x] Bổ sung 4 integration test trong CustomerBookingReservationIntegrationTest.java:
    - Tạo booking nhiều slot và gửi lại cùng yêu cầu.
    - Rollback transaction khi một trong các slot bị trùng.
    - Kiểm tra hai yêu cầu đặt sân đồng thời.
    - Kiểm tra đặt lại slot HOLD đã hết hạn.

  **Ghi chú:**
  - Sử dụng PENDING_PAYMENT cho booking cha và HOLD cho booking_slots theo Model hiện tại của nhóm.
  - MongoDB cần chạy Replica Set và có Unique Partial Index trên courtId, slotDate, startAt với điều kiện status thuộc HOLD hoặc BOOKED.
  - Đã kiểm thử API tạo booking thành công với HTTP 201 trên MongoDB Replica Set local.
  - Integration test sử dụng Database riêng có tiền tố sportbooking_it_, không ghi vào sportbooking_db.
  - Cần xác nhận kết quả chạy toàn bộ unit test và integration test trước khi tích hợp.
  - Thông tin liên hệ sử dụng hồ sơ tài khoản hiện tại. Việc lưu thông tin người nhận sân riêng cần thống nhất và bổ sung Model.
  - Giá được Backend tính lại tại thời điểm tạo booking.
  - API xem booking đã kiểm tra quyền sở hữu; việc kiểm tra điều kiện thanh toán và thời hạn giữ chỗ sẽ được hoàn thiện tại Bước 5.
  - Chưa thực hiện giao dịch thanh toán hoặc xác nhận thanh toán.
  - Tác vụ tự động cập nhật booking hết hạn sẽ được thực hiện tại Bước 7.
  - Cần phối hợp với OWNER để kiểm tra trường hợp thay đổi lịch hoạt động hoặc khóa sân đồng thời với khách đặt.
  - Không thay đổi cấu trúc Model, Repository, cấu hình MongoDB dùng chung hoặc mã nguồn của phân hệ OWNER và ADMIN.



- **Bước 5: Thanh toán 100% hoặc Đặt cọc 20% & Xác nhận Đơn đặt sân (`payments`, `bookings`, `booking_slots`)**
  - [ ] Làm API lấy thông tin đơn đặt sân để thanh toán (`GET /api/v1/bookings/{id}`): kiểm tra đơn thuộc về `currentUser.id` và kiểm tra thời hạn giữ chỗ `holdExpiresAt`.
  - [ ] Hoàn thiện giao diện Thanh toán (`/payment/:bookingId` — `PaymentPage.jsx`): hiển thị đồng hồ đếm ngược 1 giờ giữ chỗ và chỉ hiển thị 2 lựa chọn thanh toán (**Thanh toán 100%** hoặc **Đặt cọc 20%**).
  - [ ] Làm API xác nhận thanh toán đơn đặt sân (`POST /api/v1/bookings/{id}/payments`):
    - Nếu chọn Đặt cọc 20% (`DEPOSIT_20_PERCENT`): lưu giao dịch `payments` (`type = "DEPOSIT"`, `amount = depositRequired`), cập nhật `booking.paidAmount = depositRequired`, `remainingAmount = totalAmount - depositRequired`, `paymentStatus = "PARTIALLY_PAID"`.
    - Nếu chọn Thanh toán 100% (`FULL_PAYMENT`): lưu giao dịch `payments` (`type = "FULL"`, `amount = totalAmount`), cập nhật `booking.paidAmount = totalAmount`, `remainingAmount = 0`, `paymentStatus = "PAID"`.
    - Chuyển trạng thái đơn sang `booking.status = "CONFIRMED"`, `confirmedAt = Instant.now()`.
    - Chuyển toàn bộ các khung giờ của đơn trong `booking_slots` từ `"HOLD"` sang **`"BOOKED"`** (`expiresAt = null`).
  - [ ] Kết nối trang Thanh toán (`/payment/:bookingId`) và trang Kết quả thanh toán (`/payment-result/:bookingId` — `PaymentResultPage.jsx`) với API thật.

- **Bước 6: Lịch sử Đặt sân, Thanh toán nốt 80% & Hủy lịch theo Quy tắc 24h (`bookings`, `booking_slots`, `payments`)**
  - [ ] Làm API lấy danh sách đơn đặt sân của khách hàng (`GET /api/v1/bookings/me`): lọc theo `status` (`HOLD`, `CONFIRMED`, `COMPLETED`, `CANCELLED`, `EXPIRED`), tìm kiếm theo `bookingCode`, phân trang.
  - [ ] Làm API xem chi tiết đơn đặt sân kèm lịch sử các lần thanh toán (`GET /api/v1/bookings/{id}`).
  - [ ] Làm API thanh toán nốt 80% tiền còn lại (`POST /api/v1/bookings/{id}/pay-remaining`): tạo bản ghi `payments` (`type = "REMAINING"`, `amount = remainingAmount`, `status = "PAID"`), cập nhật `booking.paidAmount = totalAmount`, `remainingAmount = 0`, `paymentStatus = "PAID"`.
  - [ ] Làm API hủy đơn đặt sân của khách hàng (`POST /api/v1/bookings/{id}/cancel`):
    - Áp dụng quy tắc hoàn tiền 24 giờ so với khung giờ bắt đầu sớm nhất (`earliestStartAt`):
      - Nếu hủy trước giờ chơi **>= 24 giờ** và `paidAmount > 0`: hoàn lại 100% tiền đã trả (`isRefundEligible = true`, `refundAmount = paidAmount`), tạo bản ghi `payments` (`type = "REFUND"`, `status = "REFUNDED"`), cập nhật `booking.paymentStatus = "REFUNDED"`.
      - Nếu hủy **< 24 giờ** trước giờ chơi: không hoàn lại tiền đã cọc (`isRefundEligible = false`, `refundAmount = 0`).
    - Cập nhật `booking.status = "CANCELLED"`, `cancelledBy = "CUSTOMER"`, `cancelledAt = Instant.now()`, lưu `cancelReason`.
    - Chuyển toàn bộ `booking_slots` của đơn sang `status = "RELEASED"` để mở lại khung giờ cho người khác đặt.
  - [ ] Kết nối giao diện Lịch sử đặt sân (`/account/bookings` — `BookingsPage.jsx`) và Chi tiết đơn đặt sân (`/account/bookings/:id` — `BookingDetailPage.jsx`) với API thật.

- **Bước 7: Tự động Giải phóng Chỗ giữ quá hạn 1 giờ (`HOLD -> EXPIRED`)**
  - [ ] Viết tác vụ tự động chạy định kỳ (`@Scheduled(fixedDelay = 60000)`): tìm các đơn có `status == "HOLD"` và `holdExpiresAt < Instant.now()`, chuyển `bookings.status = "EXPIRED"` và chuyển các slot tương ứng trong `booking_slots` sang `status = "EXPIRED"`.

- **Bước 8: Khách hàng Viết Đánh giá Sân & Xem Đánh giá (`reviews`, `facilities`)**
  - [ ] Làm API khách hàng gửi đánh giá sân sau khi hoàn thành buổi chơi (`POST /api/v1/reviews`):
    - Kiểm tra đơn `bookingId` thuộc về `currentUser.id`, có `status == "COMPLETED"`, và chưa từng được đánh giá (`409 Conflict` nếu đánh giá lần 2).
    - Ảnh đính kèm được tải lên qua API `POST /api/v1/uploads/image` (lưu file ảnh vật lý trực tiếp vào thư mục `frontend/public/uploads/<timestamp>_<randomId>_<fileName>` và lưu đường dẫn `/uploads/<tên_file>` vào mảng `images`).
    - Lưu `rating` (`1..5`), `comment`, ảnh đính kèm `images` với `status = "VISIBLE"`.
    - Tự động tính lại điểm trung bình `avgRating` và tổng số lượt đánh giá `reviewCount` cập nhật vào bảng `facilities`.
  - [ ] Làm API lấy danh sách đánh giá công khai của cơ sở/sân (`GET /api/v1/reviews?facilityId=...&courtId=...`) và danh sách đánh giá của tôi (`GET /api/v1/reviews/me`).
  - [ ] Kết nối trang Viết đánh giá (`/account/reviews/new/:bookingId` — `CreateReviewPage.jsx`), Đánh giá của tôi (`/account/reviews` — `MyReviewsPage.jsx`) và mục đánh giá trên trang Chi tiết sân với API thật.

- **Bước 9: Khách hàng Gửi Khiếu nại Đơn đặt sân & Xem Lịch sử Khiếu nại (`complaints`)**
  - [ ] Làm API khách hàng gửi khiếu nại mới về đơn đặt sân (`POST /api/v1/complaints`): kiểm tra `bookingId` thuộc về `currentUser.id`, tải ảnh minh chứng lên thư mục vật lý `frontend/public/uploads/` qua `POST /api/v1/uploads/image`, lưu `subject`, `content`, đường dẫn ảnh `images` (`/uploads/<timestamp>_<randomId>_<fileName>`) với `status = "OPEN"`.
  - [ ] Làm API xem danh sách khiếu nại của tôi (`GET /api/v1/complaints/me`) và xem chi tiết khiếu nại (`GET /api/v1/complaints/{id}`).
  - [ ] Kết nối 3 trang Khiếu nại của khách hàng (`/account/complaints`, `/account/complaints/new`, `/account/complaints/:id`) với API thật.

---

# 2. THÀNH VIÊN 2 — CHỦ SÂN (`OWNER`)

### A. Danh sách các chức năng chính cần làm trước (Theo thứ tự từ trên xuống)
- **Bước 1:** Chủ sân Quản lý Cơ sở thể thao (Thêm, Sửa, Ẩn/Hiện Cơ sở).
- **Bước 2:** Chủ sân Quản lý Sân thể thao & Thiết lập Khung giờ cho thuê mẫu (`timeSlots`).
- **Bước 3:** Chủ sân Quản lý Quy tắc Giá động (Theo Thứ / Ngày cụ thể / Khung giờ).
- **Bước 4:** Chủ sân Quản lý Lịch chặn sân / Khóa giờ bảo trì.
- **Bước 5:** Chủ sân Quản lý Đơn đặt sân tại cơ sở, Thu 80% tiền còn lại & Đánh dấu Hoàn thành.
- **Bước 6:** Chủ sân Xem Lịch biểu Đặt sân Trực quan theo Cơ sở & Ngày.
- **Bước 7:** Chủ sân Thống kê Doanh thu, Báo cáo tài chính & Dashboard Tổng quan Chủ sân.
- **Bước 8:** Chủ sân Phản hồi Đánh giá & Giải trình Khiếu nại của Khách hàng.

---

### B. Danh sách các chức năng nhỏ chi tiết (Theo đúng thứ tự thực hiện)

- **Bước 1: Chủ sân Quản lý Cơ sở thể thao (`facilities`)**
  - [x] Làm API lấy danh sách cơ sở thuộc quyền sở hữu của Chủ sân (`GET /api/v1/owner/facilities`, lọc `ownerId == currentUser.id`, tìm kiếm theo tên, lọc theo `status`).
  - [x] Làm API tạo cơ sở thể thao mới (`POST /api/v1/owner/facilities`):
    - Kiểm tra quyền `OWNER`.
    - Lưu `name`, `description`, `address` (`province`, `district`, `ward`, `detail`), tọa độ `location` (`type = "Point"`, `coordinates = [lng, lat]`), danh sách tiện ích `amenities`.
    - Xử lý upload danh sách ảnh cơ sở qua `POST /api/v1/uploads/image` (lưu file ảnh vật lý trực tiếp vào thư mục `frontend/public/uploads/<timestamp>_<randomId>_<fileName>` và lưu đường dẫn `/uploads/<tên_file>` vào DB, không dùng `localStorage`).
    - Khởi tạo `ownerId = currentUser.id`, **`status = "PENDING"` (Chờ Admin xét duyệt mới được phép hoạt động công khai)**.
  - [x] Làm API xem chi tiết cơ sở của Chủ sân (`GET /api/v1/owner/facilities/{id}`) và kết nối giao diện Chi tiết cơ sở (`/owner/facilities/:id` — `OwnerFacilityDetailPage.jsx`).
  - [x] Làm API cập nhật thông tin cơ sở (`PATCH /api/v1/owner/facilities/{id}`) và đổi trạng thái hoạt động (`PATCH /api/v1/owner/facilities/{id}/status`, `/deactivate`, `/submit-review`).
  - [x] Kết nối giao diện Danh sách cơ sở (`/owner/facilities` — `OwnerFacilitiesPage.jsx`) và Form Thêm/Sửa cơ sở (`/owner/facilities/new`, `/owner/facilities/:id/edit` — `OwnerFacilityFormPage.jsx`) với API thật.

- **Bước 2: Chủ sân Quản lý Sân thể thao & Thiết lập Khung giờ cho thuê mẫu (`courts`, `operating_hours`)**
  - [x] Làm API lấy danh sách các sân của Chủ sân (`GET /api/v1/owner/courts` và `GET /api/v1/owner/facilities/{facilityId}/courts`): lọc theo cơ sở (`facilityId`), môn thể thao (`categoryId`), trạng thái (`AVAILABLE`, `MAINTENANCE`, `INACTIVE`), tìm kiếm theo tên sân, kết nối giao diện `/owner/courts` (`OwnerCourtsPage.jsx`).
  - [x] Làm API tạo sân mới kèm cấu hình khung giờ cho thuê trong ngày (`POST /api/v1/owner/courts` và `POST /api/v1/owner/facilities/{facilityId}/courts`):
    - Kiểm tra `facilityId` thuộc quyền sở hữu của Chủ sân hiện tại và `categoryId` hợp lệ (`ACTIVE`).
    - Tải ảnh sân lên thư mục vật lý `frontend/public/uploads/` qua `POST /api/v1/uploads/image` và lưu đường dẫn `/uploads/<timestamp>_<randomId>_<fileName>` vào mảng `courts.images`.
    - Lưu thông tin sân vào collection `courts`: `facilityId`, `categoryId`, `name`, `description`, `attributes` (`surface`, `size`, `indoor`, `lighting`), `capacity`, danh sách ảnh `images`, `status = "AVAILABLE"`.
    - Lưu đồng thời danh sách khung giờ cho thuê mẫu vào collection `operating_hours`: nhận mảng `timeSlots` (ví dụ `[{ startTime: "06:00", endTime: "07:00" }, { startTime: "14:00", endTime: "16:00" }]`), kiểm tra `startTime < endTime` và không chồng lấn giờ, đặt `repeatMode = "DAILY"`.
  - [x] Làm API xem chi tiết sân kèm `timeSlots` (`GET /api/v1/owner/courts/{id}`) và kết nối giao diện Chi tiết sân của Chủ sân (`/owner/courts/:id` — `OwnerCourtDetailPage.jsx`).
  - [x] Làm API cập nhật thông tin sân + khung giờ (`PATCH /api/v1/owner/courts/{id}`) và đổi trạng thái sân (`PATCH /api/v1/owner/courts/{id}/status`).
  - [x] Kết nối giao diện Danh sách sân (`/owner/courts` — `OwnerCourtsPage.jsx`) và Form Thêm/Sửa sân (`/owner/courts/new`, `/owner/courts/:id/edit` — `OwnerCourtFormPage.jsx`) với API thật.

- **Bước 3: Chủ sân Quản lý Quy tắc Giá động (`price_rules`)**
  - [x] Làm API lấy danh sách quy tắc giá theo sân (`GET /api/v1/owner/price-rules?courtId=...`): sắp xếp theo độ ưu tiên `priority` giảm dần, lọc theo trạng thái (`ACTIVE`, `INACTIVE`).
  - [x] Làm API tạo quy tắc giá mới (`POST /api/v1/owner/price-rules`): lưu `courtId`, `name`, `startTime`, `endTime` (`startTime < endTime`), `pricePerSlot` (`BigDecimal` > 0), `daysOfWeek` (`1..7`), `specificDates` (`yyyy-MM-dd`), `validFrom`, `validTo`, `priority`.
  - [x] Làm API cập nhật quy tắc giá (`PATCH /api/v1/owner/price-rules/{id}`), bật/tắt trạng thái và xóa quy tắc giá (`DELETE /api/v1/owner/price-rules/{id}`).
  - [x] Kết nối giao diện Danh sách quy tắc giá (`/owner/pricing` — `OwnerPricingPage.jsx`) và Form Tạo quy tắc giá (`/owner/pricing/new` — `OwnerPriceRuleFormPage.jsx`) với API thật.

- **Bước 4: Chủ sân Quản lý Lịch chặn sân / Khóa giờ bảo trì (`blocked_slots`)**
  - [x] Làm API lấy danh sách lịch chặn sân (`GET /api/v1/owner/blocked-slots?courtId=...&date=...`).
  - [x] Làm API tạo lịch chặn sân mới (`POST /api/v1/owner/blocked-slots`):
    - Kiểm tra `courtId`, `startAt < endAt`, `reason` bắt buộc (ví dụ: *"Bảo trì mặt cỏ"*, *"Giải đấu nội bộ"*).
    - Kiểm tra xung đột: không cho phép chặn khoảng giờ đã có khách giữ chỗ hoặc đặt (`booking_slots` đang ở trạng thái `HOLD` hoặc `BOOKED` -> trả về lỗi `409 Conflict`).
  - [x] Làm API xóa / mở khóa lịch chặn sân (`DELETE /api/v1/owner/blocked-slots/{id}`).
  - [x] Kết nối giao diện Quản lý lịch chặn sân (`/owner/blocked-slots` — `OwnerBlockedSlotsPage.jsx`) với API thật.

- **Bước 5: Chủ sân Quản lý Đơn đặt sân, Thu 80% tiền còn lại & Đánh dấu Hoàn thành (`bookings`, `payments`)**
  - [x] Làm API lấy danh sách đơn đặt sân tại các cơ sở của Chủ sân (`GET /api/v1/owner/bookings`): lọc theo `facilityId`, `courtId`, ngày đặt (`bookingDate`), trạng thái thanh toán (`paymentStatus`), tìm kiếm theo `bookingCode`, tên hoặc SĐT khách.
  - [x] Hiển thị rõ ràng **danh sách các khung giờ đặt sân** của từng đơn trên bảng Quản lý đặt sân (`/owner/bookings` — `OwnerBookingsPage.jsx`, ví dụ: `12:00 - 13:00, 14:00 - 16:00`).
  - [x] Làm API xác nhận đã thu phần tiền 80% còn lại tại sân (`POST /api/v1/owner/bookings/{id}/collect-remaining`): tạo bản ghi `payments` (`type = "REMAINING"`, `method = "CASH"`, `amount = remainingAmount`, `status = "PAID"`), cập nhật `booking.paidAmount = totalAmount`, `remainingAmount = 0`, `paymentStatus = "PAID"`.
  - [x] Làm API đánh dấu đơn đặt sân đã hoàn thành (`POST /api/v1/owner/bookings/{id}/complete`): chuyển `booking.status = "COMPLETED"`, `completedAt = Instant.now()`.
  - [x] Làm API Chủ sân hủy đơn đặt sân (`POST /api/v1/owner/bookings/{id}/cancel`): cập nhật `status = "CANCELLED"`, `cancelledBy = "OWNER"`, giải phóng `booking_slots` sang `"RELEASED"`.
  - [x] Kết nối 2 trang `/owner/bookings` (`OwnerBookingsPage.jsx`) và `/owner/bookings/:id` (`OwnerBookingDetailPage.jsx`) với API thật.

- **Bước 6: Chủ sân Xem Lịch biểu Đặt sân Trực quan (`bookings`, `booking_slots`, `blocked_slots`)**
  - [x] Làm API lấy dữ liệu lịch biểu trực quan theo cơ sở và ngày (`GET /api/v1/owner/calendar?facilityId=...&date=yyyy-MM-dd`): trả về toàn bộ các sân thuộc cơ sở cùng danh sách khung giờ Trống (`AVAILABLE`), Đang giữ chỗ (`HOLD`), Đã đặt (`BOOKED` kèm tên khách, SĐT, mã đơn) và Đang bảo trì (`BLOCKED`).
  - [x] Kết nối giao diện Lịch biểu trực quan (`/owner/calendar` — `OwnerCalendarPage.jsx`) với API thật.

- **Bước 7: Chủ sân Thống kê Doanh thu, Báo cáo & Dashboard Chủ sân (`payments`, `bookings`)**
  - [x] Làm API thống kê doanh thu & báo cáo tài chính (`GET /api/v1/owner/revenue?from=...&to=...&facilityId=...`): tính tổng doanh thu thực nhận (`paidAmount`), tổng tiền cọc đã thu, tổng tiền còn phải thu (`remainingAmount`), tổng tiền đã hoàn trả (`refundAmount`), thống kê doanh thu theo từng cơ sở/sân.
  - [x] Làm API lấy số liệu tổng quan cho Dashboard Chủ sân (`GET /api/v1/owner/dashboard/summary`): doanh thu tháng, tổng số đơn đặt sân, số ca đặt sân hôm nay, danh sách các đơn đặt sân mới nhất.
  - [x] Kết nối giao diện Doanh thu (`/owner/revenue` — `OwnerRevenuePage.jsx`) và Dashboard Chủ sân (`/owner` — `OwnerDashboardPage.jsx`) với API thật.

- **Bước 8: Chủ sân Phản hồi Đánh giá & Giải trình Khiếu nại của Khách hàng (`reviews`, `complaints`)**
  - [x] Làm API Chủ sân xem danh sách đánh giá tại cơ sở của mình (`GET /api/v1/owner/reviews`) và gửi phản hồi cho đánh giá của khách (`POST /api/v1/owner/reviews/{id}/reply`, cập nhật `ownerReply: { content, repliedAt }`).
  - [x] Làm API Chủ sân xem danh sách khiếu nại tại cơ sở của mình (`GET /api/v1/owner/complaints`) và gửi phản hồi giải trình (`POST /api/v1/owner/complaints/{id}/respond`, cập nhật `ownerResponse` và chuyển trạng thái sang `IN_PROGRESS`).
  - [x] Kết nối giao diện Quản lý đánh giá (`/owner/reviews` — `OwnerReviewsPage.jsx`) và Quản lý khiếu nại (`/owner/complaints` — `OwnerComplaintsPage.jsx`) với API thật.

---

# 3. THÀNH VIÊN 3 — QUẢN TRỊ VIÊN (`ADMIN`) & CÁC CHỨC NĂNG ĐỘC LẬP / LIÊN KẾT ĐỂ CÂN BẰNG CÔNG VIỆC

### A. Danh sách các chức năng chính cần làm trước (Theo thứ tự từ trên xuống)
- **Bước 1:** *(Độc lập - Dùng chung)* Quản lý Hồ sơ cá nhân, Upload Avatar, Đổi mật khẩu & Quên mật khẩu (của cả khách hàng, chủ sân và admin).
- **Bước 2:** *(Admin)* Quản lý Danh mục Môn thể thao (Thêm, Sửa, Ẩn/Hiện).
- **Bước 3:** *(Luồng liên kết Khách hàng + Admin)* Khách hàng Gửi Hồ sơ đăng ký Chủ sân & Admin Xét duyệt / Từ chối Hồ sơ Chủ sân.
- **Bước 4:** *(Admin)* **Admin Xét duyệt / Từ chối Cơ sở thể thao mới do Chủ sân tạo (`PENDING` -> `APPROVED` / `REJECTED`)**.
- **Bước 5:** *(Admin)* Quản lý Danh sách Người dùng & Khóa / Mở khóa Tài khoản.
- **Bước 6:** *(Admin)* Kiểm duyệt & Ẩn / Hiện các Đánh giá vi phạm trên hệ thống.
- **Bước 7:** *(Admin)* Phân xử & Giải quyết Khiếu nại giữa Khách hàng và Chủ sân.
- **Bước 8:** Quản lý Danh sách Cơ sở & Sân Yêu thích của khách hàng (`favorites`).
- **Bước 9:** Hệ thống Thông báo (`notifications`), Chuông thông báo Header, Tổng quan Tài khoản & Dashboard Thống kê Admin.

---

### B. Danh sách các chức năng nhỏ chi tiết (Theo đúng thứ tự thực hiện)

- **Bước 1: Quản lý Hồ sơ cá nhân, Upload Avatar, Đổi mật khẩu & Quên mật khẩu (`users`, `auth_sessions`)**
  - [x] Làm API lấy thông tin hồ sơ cá nhân hiện tại (`GET /api/v1/users/me`): trích xuất `userId` từ JWT Access Token, trả về thông tin đầy đủ (`id`, `fullName`, `email`, `phone`, `avatar`, `address`, `roles`, `ownerStatus`, `status`).
  - [x] Làm API cập nhật thông tin cá nhân (`PATCH /api/v1/users/me`): cho phép sửa `fullName`, `phone`, `address` (`province`, `district`, `ward`, `detail`), kiểm tra trùng `phone` (`409 Conflict`) nếu đổi sang SĐT mới.
  - [x] Làm API upload và cập nhật ảnh đại diện (`POST /api/v1/users/me/avatar` hoặc dùng `POST /api/v1/uploads/image`): kiểm tra ảnh (`jpg`, `png`, `webp`) <= 5MB, **lưu file ảnh vật lý trực tiếp vào thư mục `frontend/public/uploads/<timestamp>_<randomId>_<fileName>`** và cập nhật đường dẫn `/uploads/<tên_file>` vào `users.avatar` (không dùng `localStorage`).
  - [x] Làm API đổi mật khẩu khi đang đăng nhập (`POST /api/v1/auth/change-password`): kiểm tra `currentPassword` khớp với BCrypt hash trong DB, mã hóa `newPassword` (6–72 ký tự) và thu hồi các phiên đăng nhập cũ trong `auth_sessions`.
  - [x] Làm API yêu cầu quên mật khẩu (`POST /api/v1/auth/forgot-password`) và đặt lại mật khẩu (`POST /api/v1/auth/reset-password`).
  - [x] Kết nối giao diện Hồ sơ khách hàng (`/account/profile` — `ProfilePage.jsx`), Hồ sơ chủ sân (`/owner/profile` — `OwnerProfilePage.jsx`) và Quên mật khẩu (`/forgot-password` — `ForgotPasswordPage.jsx`) với API thật.

- **Bước 2: Admin Quản lý Danh mục Môn thể thao (`sports_categories`)**
  - [x] Làm API Admin lấy toàn bộ danh mục môn thể thao (`GET /api/v1/admin/categories`): hỗ trợ tìm kiếm theo tên/mã (`code`) và lọc theo trạng thái (`ACTIVE`, `INACTIVE`).
  - [x] Làm API Admin thêm môn thể thao mới (`POST /api/v1/admin/categories`): chuẩn hóa `code` viết hoa (`FOOTBALL`, `BADMINTON`, `TENNIS`, `PICKLEBALL`, ...), kiểm tra trùng `code` (`409 Conflict`), lưu `name`, `code`, `description`, `icon`, `status = "ACTIVE"`.
  - [x] Làm API Admin cập nhật thông tin môn thể thao & đổi trạng thái Ẩn/Hiện (`PATCH /api/v1/admin/categories/{id}`).
  - [x] Kết nối giao diện Quản lý danh mục của Admin (`/admin/categories` — `AdminCategoriesPage.jsx`) với API thật.

- **Bước 3: Luồng liên kết Đăng ký làm Chủ sân & Admin Xét duyệt Hồ sơ Chủ sân (`owner_applications`, `users`)**
  - [x] Làm API cho Khách hàng xem trạng thái hồ sơ đăng ký Chủ sân của mình (`GET /api/v1/owner-applications/me`).
  - [x] Làm API cho Khách hàng gửi hồ sơ đăng ký trở thành Chủ sân (`POST /api/v1/owner-applications`):
    - Kiểm tra user chưa phải là `OWNER` và không có hồ sơ nào đang `PENDING`.
    - Tải ảnh giấy tờ xác minh (CCCD, Giấy phép kinh doanh) lên thư mục vật lý `frontend/public/uploads/` qua `POST /api/v1/uploads/image` và lưu đường dẫn `/uploads/<timestamp>_<randomId>_<fileName>` vào mảng `documents`.
    - Lưu `businessName`, `businessAddress`, `contactPhone` và `documents`.
    - Tạo bản ghi `owner_applications` (`status = "PENDING"`) và cập nhật `users.ownerStatus = "PENDING"`.
  - [x] Làm API cho Admin lấy danh sách hồ sơ đăng ký Chủ sân (`GET /api/v1/admin/owner-applications`, lọc theo `status`, tìm kiếm, phân trang) và xem chi tiết hồ sơ (`GET /api/v1/admin/owner-applications/{id}`).
  - [x] Làm API cho Admin **Phê duyệt** hồ sơ Chủ sân (`POST /api/v1/admin/owner-applications/{id}/approve`):
    - Cập nhật `owner_applications`: `status = "APPROVED"`, `reviewedBy = adminId`, `reviewedAt = Instant.now()`.
    - Cập nhật `users`: thêm `"OWNER"` vào mảng `roles` (thành `["CUSTOMER", "OWNER"]`) và đặt `ownerStatus = "APPROVED"`.
  - [x] Làm API cho Admin **Từ chối** hồ sơ Chủ sân (`POST /api/v1/admin/owner-applications/{id}/reject`): bắt buộc nhập lý do `rejectionReason`, cập nhật `status = "REJECTED"` ở cả `owner_applications` và `users.ownerStatus`.
  - [x] Kết nối cả 3 trang Frontend: trang Khách nộp hồ sơ (`/account/owner-application` — `OwnerApplicationPage.jsx`), trang Admin danh sách hồ sơ (`/admin/owner-applications` — `AdminOwnerApplicationsPage.jsx`) và Chi tiết hồ sơ (`/admin/owner-applications/:id` — `AdminOwnerAppDetailPage.jsx`) với API thật.

- **Bước 4: Admin Xét duyệt / Từ chối Cơ sở thể thao mới của Chủ sân (`facilities`)**
  - [x] Thiết kế giao diện trang Admin Xét duyệt Cơ sở thể thao (`/admin/facilities` — `AdminFacilitiesPage.jsx`): hiển thị danh sách cơ sở mới do Chủ sân tạo đang ở trạng thái `PENDING`, lọc theo trạng thái (`PENDING`, `APPROVED`, `REJECTED`, `SUSPENDED`, `INACTIVE`), xem chi tiết hình ảnh/tọa độ/tiện ích và nút Phê duyệt / Từ chối.
  - [x] Làm API Admin lấy danh sách toàn bộ cơ sở thể thao để xét duyệt (`GET /api/v1/admin/facilities?status=PENDING&keyword=...`).
  - [x] Làm API Admin **Phê duyệt** cơ sở thể thao mới (`PATCH /api/v1/admin/facilities/{id}/approve`): chuyển `facilities.status` từ `"PENDING"` sang `"APPROVED"` để cơ sở bắt đầu hoạt động và hiển thị công khai.
  - [x] Làm API Admin **Từ chối** cơ sở thể thao (`PATCH /api/v1/admin/facilities/{id}/reject`): chuyển `facilities.status` sang `"REJECTED"`.
  - [x] Kết nối trang `/admin/facilities` (`AdminFacilitiesPage.jsx`) với API thật.

- **Bước 5: Admin Quản lý Danh sách Người dùng & Khóa / Mở khóa Tài khoản (`users`, `auth_sessions`)**
  - [x] Làm API Admin lấy danh sách người dùng (`GET /api/v1/admin/users`): tìm kiếm theo `fullName`, `email`, `phone`; lọc theo vai trò (`CUSTOMER`, `OWNER`, `ADMIN`) và trạng thái (`ACTIVE`, `INACTIVE`, `BANNED`); phân trang.
  - [x] Làm API Admin xem chi tiết người dùng (`GET /api/v1/admin/users/{id}`).
  - [x] Làm API Admin khóa hoặc mở khóa tài khoản (`PATCH /api/v1/admin/users/{id}/status`):
    - Không cho phép Admin tự khóa chính mình.
    - Khi chuyển sang `"BANNED"` hoặc `"INACTIVE"`, tự động thu hồi toàn bộ các phiên đăng nhập đang hoạt động của user đó trong bảng `auth_sessions` (`revokedAt = Instant.now()`).
  - [x] Kết nối giao diện Quản lý người dùng (`/admin/users` — `AdminUsersPage.jsx`) với API thật.

- **Bước 6: Admin Kiểm duyệt & Ẩn / Hiện Đánh giá vi phạm (`reviews`, `facilities`)**
  - [x] Làm API Admin lấy danh sách toàn bộ đánh giá trên hệ thống (`GET /api/v1/admin/reviews`): lọc theo số sao (`rating`), trạng thái (`VISIBLE`, `HIDDEN`), cơ sở (`facilityId`), phân trang.
  - [x] Làm API Admin đổi trạng thái Ẩn / Hiện đánh giá (`PATCH /api/v1/admin/reviews/{id}/status`): khi ẩn hoặc hiện lại đánh giá, tự động tính lại `avgRating` và `reviewCount` của cơ sở (`facilities`) tương ứng.
  - [x] Kết nối giao diện Kiểm duyệt đánh giá của Admin (`/admin/reviews` — `AdminReviewsPage.jsx`) với API thật.

- **Bước 7: Admin Phân xử & Giải quyết Khiếu nại (`complaints`)**
  - [x] Làm API Admin lấy danh sách toàn bộ khiếu nại trên sàn (`GET /api/v1/admin/complaints`, lọc theo `status`: `OPEN`, `IN_PROGRESS`, `RESOLVED`, `REJECTED`, `CLOSED`) và xem chi tiết khiếu nại (`GET /api/v1/admin/complaints/{id}`).
  - [x] Làm API Admin cập nhật quyết định xử lý khiếu nại (`POST /api/v1/admin/complaints/{id}/resolve`): lưu vào sub-document `adminResolution: { resolvedBy: adminId, decision, note, resolvedAt: Instant.now() }` và cập nhật `status` (`RESOLVED`, `REJECTED` hoặc `CLOSED`).
  - [x] Kết nối 2 trang Khiếu nại của Admin (`/admin/complaints` — `AdminComplaintsPage.jsx` và `/admin/complaints/:id` — `AdminComplaintDetailPage.jsx`) với API thật.

- **Bước 8: Quản lý Danh sách Cơ sở & Sân Yêu thích (`favorites`)** *(Chức năng độc lập nhận thêm)*
  - [x] Làm API lấy danh sách Cơ sở & Sân yêu thích của người dùng (`GET /api/v1/favorites?targetType=FACILITY|COURT`): đính kèm thông tin chi tiết của Cơ sở (`facilities`) hoặc Sân (`courts`).
  - [x] Làm API thêm vào danh sách yêu thích (`POST /api/v1/favorites`) và xóa khỏi yêu thích (`DELETE /api/v1/favorites/{id}`).
  - [x] Kết nối trang Yêu thích (`/account/favorites` — `FavoritesPage.jsx`) và nút Trái tim trên trang Chi tiết cơ sở / Chi tiết sân với API thật.

- **Bước 9: Hệ thống Thông báo, Trang Tổng quan Tài khoản & Dashboard Thống kê Admin (`notifications`)**
  - [x] Xây dựng `NotificationService.createNotification(userId, type, title, body, referenceType, referenceId)` dùng chung toàn hệ thống để tạo thông báo khi Đặt sân, Thanh toán, Duyệt hồ sơ Chủ sân, Duyệt cơ sở thể thao hoặc Giải quyết khiếu nại.
  - [x] Làm API lấy danh sách thông báo của người dùng hiện tại (`GET /api/v1/notifications`) và đếm số thông báo chưa đọc (`GET /api/v1/notifications/unread-count`).
  - [x] Làm API đánh dấu đã đọc 1 thông báo (`PATCH /api/v1/notifications/{id}/read`) và đánh dấu đọc tất cả (`POST /api/v1/notifications/read-all`).
  - [x] Kết nối chuông thông báo trên `PublicHeader.jsx`, trang Thông báo (`/account/notifications` — `NotificationsPage.jsx`) và trang Tổng quan tài khoản (`/account` — `AccountOverviewPage.jsx`) với API thật, xóa `notificationMockService`.
  - [x] Làm API Thống kê tổng quan cho Admin Dashboard (`GET /api/v1/admin/dashboard/summary`): đếm người dùng theo vai trò, hồ sơ Chủ sân chờ duyệt (`PENDING`), cơ sở mới chờ duyệt (`PENDING`), môn thể thao, đánh giá và khiếu nại; kết nối trang `/admin` (`AdminDashboardPage.jsx`).

---

# 4. BẢNG SO SÁNH & CÂN BẰNG KHỐI LƯỢNG CÔNG VIỆC CỦA 3 THÀNH VIÊN

- **Thành viên 1 (Khách vãng lai & Khách hàng đặt sân):**
  - Số nhóm chức năng chính: **9 Bước**
  - Số chức năng nhỏ (Micro-features): **30 mục**
  - Độ phức tạp trọng tâm: Tìm kiếm/Lọc sân, Tính khung giờ trống, Giữ chỗ 1 giờ (`HOLD`), Thanh toán 100% / Cọc 20%, Hủy lịch hoàn tiền 24h.
- **Thành viên 2 (Chủ sân — `OWNER`):**
  - Số nhóm chức năng chính: **9 Bước**
  - Số chức năng nhỏ (Micro-features): **30 mục**
  - Độ phức tạp trọng tâm: CRUD Cơ sở, CRUD Sân + Khung giờ mẫu (`timeSlots`), Quy tắc giá động, Khóa lịch bảo trì, Quản lý đơn đặt sân của khách, Lịch biểu trực quan & Thống kê doanh thu.
- **Thành viên 3 (Admin + Các chức năng độc lập/liên kết):**
  - Số nhóm chức năng chính: **9 Bước**
  - Số chức năng nhỏ (Micro-features): **30 mục**
  - Độ phức tạp trọng tâm: Hồ sơ cá nhân & Đổi/Quên mật khẩu, Luồng nộp & duyệt hồ sơ Chủ sân, Quản lý Danh mục môn & Khóa User, Kiểm duyệt Đánh giá, Phân xử Khiếu nại, Yêu thích (`favorites`), Hệ thống Thông báo (`notifications`) & Dashboard Admin.
