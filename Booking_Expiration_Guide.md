Hướng dẫn tự động giải phóng chỗ giữ quá hạn – Bước 7
1. Chức năng đã triển khai
Giữ nguyên thời hạn giữ chỗ 1 giờ kể từ lúc tạo booking.
Tự động tìm đơn chờ thanh toán đã hết hạn và chuyển sang `EXPIRED`.
Giải phóng các slot `HOLD` của đơn sang `RELEASED`.
Cập nhật booking và slot trong cùng MongoDB Transaction.
Không giải phóng đơn đã đặt cọc hoặc thanh toán đủ.
Hiển thị thông báo hết hạn trên trang chi tiết đơn và cho phép khách hàng đặt sân mới.
2. Các file thay đổi
File	Nội dung
`backend/src/main/java/com/example/backend/BackendApplication.java`	Bật hỗ trợ Spring Scheduling bằng `@EnableScheduling`.
`backend/src/main/java/com/example/backend/services/BookingExpirationService.java`	Kiểm tra điều kiện và xử lý từng booking hết hạn trong transaction.
`backend/src/main/java/com/example/backend/services/BookingExpirationScheduler.java`	Quét định kỳ, giới hạn batch, ghi log và xử lý lỗi riêng từng đơn.
`backend/src/test/java/com/example/backend/services/CustomerPaymentTransactionIntegrationTest.java`	Bổ sung 8 Integration Test (IT36–IT43).
`frontend/src/pages/customer/BookingDetailPage.jsx`	Thông báo đơn hết hạn và liên kết đặt sân mới.
3. Quy tắc nghiệp vụ
Booking phải có `status = PENDING_PAYMENT`, `paymentStatus = UNPAID` hoặc `PAYMENT_FAILED`, `holdExpiresAt <= now` và `priceDetails.paidAmount = 0`.
Nếu booking có slot `BOOKED`, service bỏ qua để tránh giải phóng nhầm.
Booking hợp lệ chuyển sang `EXPIRED`; các slot còn `HOLD` chuyển thành `RELEASED`, `expiresAt = null`.
Giữ nguyên snapshot giá, trạng thái thanh toán, thời hạn giữ chỗ lịch sử và dữ liệu giao dịch. Không xóa booking hoặc slot.
Dùng thời gian UTC (`Instant`) để so sánh thời hạn.
Theo model hiện tại, booking dùng `PENDING_PAYMENT` thay cho `HOLD`, slot dùng `RELEASED` thay cho `EXPIRED` như cách diễn đạt trong tài liệu phân công. Không thêm trạng thái mới.
4. Cấu hình và khởi động
Scheduler mặc định không được kích hoạt. Cần bật rõ ràng bằng `sportbooking.booking.expiration.enabled=true` sau khi thống nhất với nhóm.
Thuộc tính	Giá trị mặc định
`sportbooking.booking.expiration.enabled`	Tắt nếu không khai báo
`sportbooking.booking.expiration.fixed-delay-ms`	60000
`sportbooking.booking.expiration.initial-delay-ms`	60000
Batch size	100 booking/lượt
MongoDB cần hỗ trợ transaction (replica set `rs0` trong môi trường local). Trong CMD tại thư mục `backend`, chỉ khi được phép chạy Scheduler trên database dự án:
```cmd
set "SPRING_DATA_MONGODB_URI=mongodb://localhost:27017/sportbooking_db?replicaSet=rs0"
set "SPRING_DATA_MONGODB_DATABASE=sportbooking_db"
set "SPRING_PROFILES_ACTIVE=demo"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true --sportbooking.booking.expiration.enabled=true"
```
Nếu chưa được phép thay đổi các đơn hiện có, thay `expiration.enabled=true` bằng `expiration.enabled=false`. Thanh toán DEMO là chế độ thử nghiệm độc lập với Scheduler, không phát sinh tiền thật.
Scheduler chạy theo fixed delay, tức lượt kế tiếp bắt đầu sau khi lượt trước kết thúc và hết thời gian delay. Thời điểm hết hạn không nhất thiết trùng chính xác với thời điểm dữ liệu được cập nhật. Backend thanh toán vẫn kiểm tra hạn giữ chỗ riêng.
5. Kiểm thử tự động
Tại CMD thư mục `backend`:
```cmd
set "RUN_PAYMENT_INTEGRATION_TESTS=true"
mvnw.cmd -o "-Dtest=CustomerPaymentTransactionIntegrationTest" test
set "RUN_PAYMENT_INTEGRATION_TESTS="
```
Integration Test tạo database `sportbooking_it_payment_` kèm UUID riêng, không sử dụng `sportbooking_db` và chỉ dọn dẹp database kiểm thử có tên đúng mẫu.
Test	Nội dung
IT36	Scheduler xử lý booking hết hạn; chạy lại không tạo thay đổi trùng.
IT37	Không xử lý booking chưa hết hạn.
IT38	Bảo vệ booking đã đặt cọc.
IT39	Bảo vệ booking đã thanh toán đủ.
IT40	Đặt lại khung giờ đã được giải phóng.
IT41	Từ chối thanh toán DEMO sau khi hết hạn.
IT42	Xử lý xác nhận thanh toán muộn đồng thời với hết hạn.
IT43	Rollback khi cập nhật slot thất bại do validator trong database test.
Tổng dự kiến: 43 Integration Test (35 test cũ + 8 test mới). Người thực hiện đã xác nhận chạy thành công; chưa đính kèm log chi tiết trong tài liệu này.
6. Kiểm thử website trên database riêng
Sử dụng database local `sportbooking_it_expiration_web` đã chuẩn bị các collection, dữ liệu sân, tài khoản thử nghiệm và index cần thiết. Không sử dụng database chứa dữ liệu thật để giả lập hết hạn.
```cmd
set "SPRING_DATA_MONGODB_URI=mongodb://localhost:27017/sportbooking_it_expiration_web?replicaSet=rs0"
set "SPRING_DATA_MONGODB_DATABASE=sportbooking_it_expiration_web"
set "SPRING_PROFILES_ACTIVE=demo"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true --sportbooking.booking.expiration.enabled=true --sportbooking.booking.expiration.fixed-delay-ms=5000 --sportbooking.booking.expiration.initial-delay-ms=5000"
```
Database kiểm thử cần unique partial index `booking_slots` trên `(courtId, slotDate, startAt)` với `status: {$in: ["HOLD", "BOOKED"]}`. Nếu kiểm thử thanh toán, cần thêm unique partial index `payments.transactionCode` và `payments.providerEventId` với filter `$type: "string"` tương ứng. Không bỏ qua kiểm tra index trong Backend.
Frontend:
```cmd
set "VITE_PAYMENT_DEMO_ENABLED=true"
npm run dev
```
Đăng nhập CUSTOMER trong database kiểm thử, tạo đơn mới và chưa thanh toán.
Lấy bookingId của đơn vừa tạo. Kiểm tra đúng database test trước khi cập nhật hạn giữ chỗ.
Trong mongosh, thay `BOOKING_ID` bằng ID đơn test:
```javascript
const testDb = db.getSiblingDB("sportbooking_it_expiration_web");
testDb.bookings.updateOne(
  { _id: ObjectId("BOOKING_ID"), status: "PENDING_PAYMENT", paymentStatus: "UNPAID" },
  { $set: { holdExpiresAt: new Date(Date.now() - 60000) } }
);
```
Kiểm tra log `Booking expired: ...` và tổng số đơn đã xử lý.
Kiểm tra booking `EXPIRED`, slot `RELEASED`, `expiresAt = null`.
Tải lại trang thanh toán và lịch sử đặt sân. Đơn hết hạn không thể tiếp tục thanh toán; kiểm tra thông báo trong chi tiết đơn và khả năng đặt lại slot.
Chạy `npx eslint src/pages/customer/BookingDetailPage.jsx` và `npm run build` tại thư mục frontend.
Người thực hiện xác nhận luồng hết hạn trên website hoạt động. Chưa đính kèm log kiểm thử thực tế hoặc build của Bước 7.
Sau khi thử nghiệm, dừng Backend và đặt lại cả URI lẫn tên database về `sportbooking_db`. Khởi động lại với Scheduler tắt nếu chưa được nhóm cho phép bật. Đăng xuất và đăng nhập lại. Không cần xóa database kiểm thử; lưu ý bảo vệ dữ liệu tài khoản đã sao chép, không chia sẻ bản sao database hoặc hash mật khẩu.
7. Toàn vẹn dữ liệu và tích hợp
Transaction cập nhật booking và slot cùng nhau; lỗi khi release slot sẽ rollback booking.
Cập nhật booking có điều kiện theo trạng thái và thời hạn. Chạy lại không xử lý booking đã `EXPIRED`.
Scheduler xử lý tối đa 100 ứng viên mỗi lượt, dùng cursor theo `_id`, ghi log riêng từng lỗi và quay vòng quét lại. Khi nhiều đơn hoặc có lỗi, xử lý có thể chậm hơn 60 giây.
Cơ chế giải phóng slot hết hạn khi có yêu cầu đặt lại từ Bước 4 vẫn được giữ nguyên.
Không ghi nhận thanh toán DEMO thành công sau khi hết hạn. Xác nhận thanh toán tin cậy đến muộn có thể được ghi `REFUND_PENDING` để đối soát; không tự hoàn tiền thật.
Payment `PENDING` được giữ lại, không tự chuyển `FAILED` khi hết hạn, để không làm mất khả năng đối soát giao dịch đến muộn.
Commit Bước 7 chỉ thay đổi các file liệt kê ở mục 2, không sửa trực tiếp nghiệp vụ OWNER hoặc cấu trúc model.
8. Giới hạn và nội dung cần review
Scheduler mặc định tắt để tránh tự thay đổi dữ liệu ngoài phạm vi thử nghiệm; nhóm cần thống nhất cấu hình môi trường triển khai.
Các test mới kiểm tra logic gọi Scheduler trực tiếp, rollback và một tình huống thanh toán đến muộn đồng thời. Chưa có test tự động cho batch trên 100 booking, nhiều instance Scheduler hoặc cuộc đua thanh toán ngay sát thời điểm hết hạn.
Chưa triển khai đối soát/hoàn tiền qua cổng thanh toán thật. Không đánh dấu hoàn tiền thành công chỉ vì giữ chỗ hết hạn.
Chính sách hủy đơn và những thay đổi OWNER ở Bước 6 được ghi riêng trong `Customer_Booking_Management_Guide.md`; không thay đổi chính sách đó tại Bước 7.
Cần review Pull Request theo thứ tự phụ thuộc các nhánh trước khi merge vào `main`.