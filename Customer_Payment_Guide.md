# Hướng dẫn chức năng thanh toán của khách hàng

## 1. Chức năng đã triển khai

- Kiểm tra điều kiện thanh toán đơn đặt sân.
- Hỗ trợ đặt cọc 20% hoặc thanh toán 100%.
- Tạo yêu cầu thanh toán và chống tạo giao dịch trùng bằng Idempotency-Key.
- Xác nhận thanh toán bằng MongoDB Transaction.
- Thanh toán mô phỏng trực tiếp trên giao diện.
- Hiển thị kết quả thanh toán từ Backend.
- Kiểm tra quyền CUSTOMER và quyền sở hữu giao dịch.

## 2. Danh sách API

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | /api/v1/bookings/{bookingId} | Thông tin đơn đặt sân |
| POST | /api/v1/bookings/{bookingId}/payments | Tạo yêu cầu thanh toán |
| GET | /api/v1/bookings/{bookingId}/payments | Danh sách giao dịch của đơn |
| GET | /api/v1/payments/{paymentId} | Chi tiết giao dịch |
| POST | /api/v1/payments/{paymentId}/simulate | Xác nhận thanh toán mô phỏng |

## 3. Khởi động Backend

Thực hiện trong CMD tại thư mục backend:

```
set "SPRING_DATA_MONGODB_URI=mongodb://localhost:27017/sportbooking_db?replicaSet=rs0"
set "SPRING_PROFILES_ACTIVE=demo"
mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true"
```

## 4. Khởi động Frontend

Thực hiện trong CMD tại thư mục frontend:

```
set "VITE_PAYMENT_DEMO_ENABLED=true"
npm run dev
```

Truy cập http://localhost:5173.

## 5. Quy trình thanh toán

1. Đăng nhập bằng tài khoản CUSTOMER.
2. Chọn sân, ngày và khung giờ.
3. Xác nhận đặt sân.
4. Chọn đặt cọc 20% hoặc thanh toán 100%.
5. Tạo yêu cầu thanh toán.
6. Nhấn Thanh toán mô phỏng.
7. Xem trạng thái giao dịch.

## 6. Trạng thái dữ liệu sau khi thanh toán

| Thuộc tính | Đặt cọc 20% | Thanh toán 100% |
|---|---|---|
| Booking status | CONFIRMED | CONFIRMED |
| Booking paymentStatus | DEPOSIT_PAID | PAID |
| Payment status | PAID | PAID |
| Payment provider | DEMO | DEMO |
| Booking slot status | BOOKED | BOOKED |
| Paid amount | 20% | 100% |
| Remaining amount | 80% | 0% |

## 7. Bảo mật và toàn vẹn dữ liệu

- Kiểm tra quyền truy cập và quyền sở hữu đơn đặt sân.
- Kiểm tra thời hạn giữ chỗ trước khi xác nhận thanh toán.
- Chống tạo và xác nhận giao dịch trùng lặp.
- Sử dụng MongoDB Transaction để đảm bảo tính nhất quán giữa bookings, payments và booking_slots.
- API thanh toán mô phỏng mặc định bị vô hiệu hóa, không được bật trong môi trường production.
- Thanh toán mô phỏng không phát sinh giao dịch tiền thật.
- Kiểm thử tích hợp sử dụng database riêng, không tác động đến database chính.

## 8. Phạm vi phát triển tiếp theo

- Lịch sử đặt sân của khách hàng.
- Chi tiết đơn đặt sân từ Database thật.
- Thanh toán 80% còn lại.
- Hủy đơn và xử lý hoàn tiền.