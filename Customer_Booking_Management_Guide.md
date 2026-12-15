Hướng dẫn quản lý đơn đặt sân của khách hàng – Bước 6
Thành viên thực hiện: Nguyễn Trọng Nhân (CUSTOMER/GUEST)
Nhánh: `feat/customer-booking-management`
Nhánh đích của Pull Request: `feat/customer-payment`
1. Chức năng đã triển khai
Lịch sử đặt sân từ database: lọc trạng thái, tìm theo mã đơn, phân trang.
Chi tiết đơn, thông tin sân, khung giờ, số tiền đã trả và lịch sử giao dịch.
Thanh toán mô phỏng 80% còn lại của đơn đã đặt cọc 20%.
Hủy đơn đủ điều kiện, hoàn tiền mô phỏng và giải phóng khung giờ.
Kiểm tra vai trò CUSTOMER, quyền sở hữu đơn, trạng thái và số tiền tại Backend.
MongoDB Transaction, chống giao dịch trùng và xử lý xung đột giữa CUSTOMER và OWNER.
Giao diện xác nhận thanh toán/hủy đơn, ngăn gửi yêu cầu đồng thời và tải lại dữ liệu từ Backend sau xử lý.
2. Danh sách API
Method	Endpoint	Chức năng
GET	`/api/v1/bookings/me`	Lịch sử đặt sân của khách hàng
GET	`/api/v1/bookings/{bookingId}`	Chi tiết đơn thuộc khách hàng
GET	`/api/v1/bookings/{bookingId}/payments`	Lịch sử giao dịch của đơn
GET	`/api/v1/payments/{paymentId}`	Chi tiết giao dịch
POST	`/api/v1/bookings/{bookingId}/pay-remaining`	Thanh toán phần còn lại (DEMO)
POST/PATCH	`/api/v1/bookings/{bookingId}/cancel`	Hủy đơn và hoàn tiền (DEMO)
Ví dụ lấy lịch sử: `GET /api/v1/bookings/me?status=CONFIRMED&page=0&size=10&sort=createdAt,desc`. Có thể thêm `keyword` để tìm mã đơn. Phân trang bắt đầu từ 0. Trạng thái `HOLD` trong truy vấn được ánh xạ sang `PENDING_PAYMENT`.
Các API của CUSTOMER yêu cầu đăng nhập và Bearer token. API thanh toán phần còn lại không cần request body; số tiền được xác định tại Backend. API hủy đơn nhận JSON:
```json
{
  "reason": "Thay đổi kế hoạch"
}
```
Lý do hủy không được để trống, tối đa 500 ký tự sau khi trim. POST và PATCH gọi cùng nghiệp vụ để tương thích hai tài liệu dự án.
3. Khởi động và kiểm thử thủ công
Yêu cầu: MongoDB chạy replica set `rs0`, database dự án đã được thiết lập theo `HuongdantaoDB.md`, các index giao dịch và chống trùng slot đã được tạo. Dùng CMD Windows.
Backend (tại thư mục `backend`):
```cmd
set "SPRING_DATA_MONGODB_URI=mongodb://localhost:27017/sportbooking_db?replicaSet=rs0"
set "SPRING_PROFILES_ACTIVE=demo"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true"
```
Frontend (tại thư mục `frontend`):
```cmd
set "VITE_PAYMENT_DEMO_ENABLED=true"
npm run dev
```
`-o` dùng cache Maven hiện có; bỏ `-o` nếu cần tải dependency và có kết nối mạng.
Swagger: http://localhost:8081/swagger-ui/index.html
Website: http://localhost:5173
Lịch sử đặt sân: http://localhost:5173/account/bookings
Đăng nhập CUSTOMER, tạo đơn DEMO mới ở khung giờ còn trống, đặt cọc 20%, rồi vào chi tiết đơn. Chọn thanh toán phần còn lại, xác nhận DEMO, kiểm tra số tiền và lịch sử giao dịch. Dùng một đơn DEMO còn thời hạn hủy để kiểm tra hủy đơn, nhập lý do và xác nhận. Kiểm tra trạng thái tại website, Swagger và MongoDB Compass. Chỉ dùng đơn dành cho kiểm thử thủ công vì hủy đơn thay đổi dữ liệu dự án.
4. Quy tắc thanh toán phần còn lại
Chỉ xử lý đơn `CONFIRMED`, `DEPOSIT_PAID`, lựa chọn `DEPOSIT_20_PERCENT`, có giao dịch cọc DEMO hợp lệ và số tiền còn lại hợp lệ.
Không thu trùng khi đã có giao dịch REMAINING thành công hoặc giao dịch đang chờ xử lý.
Tạo giao dịch `REMAINING`, `PAID`, `ONLINE`, provider `DEMO`.
Cập nhật `priceDetails.paidAmount` bằng tổng tiền, `remainingAmount = 0`, `paymentStatus = PAID`; giữ booking `CONFIRMED` và slot `BOOKED`.
Mã giao dịch `REMAINING-<bookingId>`, providerEventId `remaining:<bookingId>` dùng chung với luồng OWNER thu tiền tại sân; các index unique hỗ trợ chống ghi nhận trùng.
Gửi lại yêu cầu đã thành công trong luồng DEMO trả về giao dịch đã ghi nhận nếu đủ điều kiện replay; không tạo giao dịch thứ hai. Kết quả replay là lịch sử giao dịch, không phải trạng thái mới nhất của đơn.
5. Chính sách hủy và hoàn tiền đang áp dụng
Cần trưởng nhóm Nhật xác nhận trước khi thống nhất chính sách cuối cùng.
Tài liệu	Quy định
`Phan_Cong_Cong_Viec_3_Thanh_Vien.md`	Hoàn tiền nếu hủy trước giờ chơi ít nhất 24 giờ; hủy muộn hơn không hoàn tiền
`Database_Design.md`	Hủy trong 24 giờ kể từ lúc tạo đơn; quá hạn không cho hủy
`SportBooking_Backend_Functions_API_Security_Guidelines.md`	Hủy trong 24 giờ kể từ lúc tạo đơn; quá hạn không cho hủy; chỉ xác nhận hoàn tiền theo kết quả provider
Bước 6 tạm thời giữ quy tắc phù hợp với Database Design, Security Guidelines và trường `cancellationDeadline = createdAt + 24h` hiện có. Chỉ cho CUSTOMER hủy đơn `CONFIRMED` đã đặt cọc hoặc thanh toán đủ, chưa bắt đầu khung giờ chơi và còn thời hạn. Backend kiểm tra bằng thời gian UTC. Đơn chưa thanh toán không được hủy bằng API này; nghiệp vụ tự giải phóng giữ chỗ quá hạn thuộc Bước 7.
Chỉ hoàn khoản tiền đã thu từ các giao dịch DEMO hợp lệ, đối chiếu tổng giao dịch với số tiền đã trả. Không tự động hoàn tiền mặt hoặc khoản thu tại sân (`AT_VENUE`), không xử lý hoàn tiền thật hoặc giao dịch chưa xác nhận.
Sau khi hủy thành công trong một transaction:
`bookings.status = CANCELLED`, `paymentStatus = REFUNDED`, `cancelledBy = CUSTOMER`, lưu thời điểm và lý do hủy.
Tất cả slot `BOOKED` của đơn chuyển thành `RELEASED`, `expiresAt = null`.
Tạo đúng một bản ghi `REFUND`, `REFUNDED`, provider `DEMO`, số tiền bằng số tiền đã trả; mã giao dịch `REFUND-<bookingId>`, providerEventId `refund:<bookingId>`.
Giữ nguyên giao dịch thu ban đầu và snapshot giá, không xóa dữ liệu lịch sử. Số tiền đã hoàn được hiển thị dựa trên giao dịch REFUND.
Ví dụ đơn 500.000 VND:
Tình huống	Đã trả	Hoàn mô phỏng
Đặt cọc 20%	100.000	100.000
Thanh toán đủ hoặc đã trả nốt 80% bằng DEMO	500.000	500.000
Quá thời hạn 24 giờ trả `422 CANCELLATION_WINDOW_EXPIRED`. Trạng thái không hợp lệ, xung đột hoặc giao dịch không hỗ trợ hoàn DEMO bị từ chối. Gửi lại yêu cầu hủy CUSTOMER đã hoàn DEMO thành công trả bản ghi hoàn tiền cũ. Nếu kết quả transaction chưa xác định, tải lại dữ liệu để kiểm tra trước khi thao tác tiếp.
6. Ghi chú thay đổi code của thành viên Nhật (OWNER)
File: `backend/src/main/java/com/example/backend/services/OwnerBookingService.java`.
Nhằm bảo đảm tính nhất quán với luồng thanh toán CUSTOMER, Bước 6 đã sửa những phần sau:
Phương thức	Thay đổi
`collectRemainingPayment`	Chỉ thu cho đơn CONFIRMED + DEPOSIT_PAID, kiểm tra số tiền và giao dịch hiện có. Cập nhật booking và tạo payment REMAINING trong cùng transaction.
`collectRemainingPayment`	Ghi provider AT_VENUE và dùng chung transactionCode/providerEventId với CUSTOMER để ngăn thu trùng. Giữ phương thức CASH/BANK_TRANSFER/ONLINE theo luồng OWNER.
`runBookingTransaction`	Bổ sung helper sử dụng MongoDatabaseFactory, MongoTransactionManager, TransactionTemplate; xử lý duplicate key và xung đột transaction, báo kết quả chưa xác định để tải lại dữ liệu.
`completeBooking`	Bọc nghiệp vụ cũ trong transaction, tách `completeBookingInternal` để hạn chế ghi đè trạng thái khi thao tác đồng thời.
`cancelBookingByOwner`	Bọc nghiệp vụ cũ trong transaction, tách `cancelBookingByOwnerInternal` để hạn chế xung đột với CUSTOMER.
Không đổi route API OWNER hoặc thêm trường model/collection mới trong Bước 6. Điều kiện thu phần còn lại của OWNER đã chặt hơn so với trước; cần Nhật review và kiểm thử lại giao diện OWNER. Các thao tác transaction cần replica set.
Tồn tại cần Nhật xử lý: Logic hủy của OWNER hiện vẫn gán `REFUNDED` cho booking có tiền đã thu nhưng chưa tạo bản ghi REFUND tương ứng hoặc xác nhận hoàn tiền từ provider. Bước 6 chỉ bọc logic cũ trong transaction, chưa thay đổi chính sách hủy/hoàn tiền của OWNER. Cần thống nhất xử lý các khoản DEMO, khoản thu tại sân và hoàn tiền thực tế; không coi trạng thái này là bằng chứng đã hoàn tiền. Giao diện CUSTOMER dựa vào bản ghi REFUND để hiển thị tiền hoàn, nên có thể không khớp với trạng thái của đơn do OWNER hủy theo logic cũ.
7. Kiểm thử tự động
Tại thư mục `backend`, CMD Windows:
```cmd
set "RUN_BOOKING_INTEGRATION_TESTS=true"
set "RUN_PAYMENT_INTEGRATION_TESTS=true"
mvnw.cmd -o "-Dtest=CustomerBookingReservationServiceTest,CustomerBookingReservationIntegrationTest,CustomerPaymentServiceTest,CustomerPaymentTransactionServiceTest,CustomerPaymentTransactionIntegrationTest" test
set "RUN_BOOKING_INTEGRATION_TESTS="
set "RUN_PAYMENT_INTEGRATION_TESTS="
```
Các integration test dùng database kiểm thử riêng có tiền tố `sportbooking_it_`, không reseed hoặc xóa database `sportbooking_db`.
6 integration test đặt sân, lịch sử và phân trang.
35 integration test thanh toán, hủy và hoàn tiền: quyền sở hữu, replay, quá hạn, rollback, giải phóng slot, đặt lại slot, xung đột thu tiền/hủy đơn giữa CUSTOMER và OWNER.
Các unit test đặt sân và thanh toán hiện có.
Tại thư mục `frontend`:
```cmd
npx eslint src/pages/customer/BookingsPage.jsx src/pages/customer/BookingDetailPage.jsx src/services/customerBookingService.js src/services/customerPaymentService.js
npm run build
```
Ghi nhận kiểm thử: người thực hiện xác nhận các kiểm thử Backend, Swagger, giao diện và tắt DEMO đã thành công. Log ESLint không báo lỗi; Vite build thành công (1.943 modules), có cảnh báo chunk JavaScript vượt 500 kB (946,68 kB), không làm build thất bại. Chưa đính kèm log chi tiết kết quả từng test Backend hoặc kiểm thử toàn bộ hệ thống OWNER.
8. Tắt chế độ DEMO và giới hạn triển khai
Dừng Backend, khởi động lại với:
```cmd
set "SPRING_PROFILES_ACTIVE="
set "SPORTBOOKING_PAYMENT_DEMO_ENABLED="
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=false"
```
Dừng Frontend, khởi động lại với:
```cmd
set "VITE_PAYMENT_DEMO_ENABLED=false"
npm run dev
```
Các controller simulate, pay-remaining và cancel DEMO chỉ được đăng ký khi profile `demo` hoạt động, không có `prod`/`production`, và property `sportbooking.payment.demo-enabled=true`. Giao diện mô phỏng chỉ hoạt động trong Vite DEV với cờ bật rõ ràng. Kiểm tra Swagger không còn các route DEMO; lịch sử đặt sân và giao dịch vẫn truy cập được. Việc ẩn nút không thay thế kiểm soát Backend.
Bước 6 phục vụ đồ án với tiền mô phỏng; chưa tích hợp cổng thanh toán, webhook xác nhận hoàn tiền thật hay cơ chế hoàn khoản thu tại sân. Chưa có API hủy/hoàn tiền CUSTOMER ngoài chế độ DEMO. Cần hoàn thiện các nghiệp vụ này nếu triển khai thực tế. Chưa xử lý toàn bộ kiểm thử hồi quy OWNER; chưa coi kiểm thử tải/độ bền giao dịch là hoàn tất.
9. Phạm vi tiếp theo
Bước 7: Tự động xử lý đơn giữ chỗ quá hạn 1 giờ và giải phóng slot.
Bước 8: Viết và xem đánh giá sân.
Bước 9: Gửi khiếu nại và theo dõi xử lý.
Thống nhất chính sách hủy 24 giờ và xử lý hoàn tiền OWNER với trưởng nhóm.