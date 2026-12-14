Hướng dẫn chức năng đánh giá sân — Bước 8
Dự án: SportBooking NoSQL  
Phụ trách: Nguyễn Trọng Nhân — CUSTOMER/GUEST  
Nhánh: `feat/customer-reviews`  
Nhánh cơ sở: `feat/booking-hold-expiration`
1. Phạm vi
CUSTOMER gửi đánh giá sau khi đơn đặt sân của chính mình có trạng thái `COMPLETED`.
Một booking chỉ có một đánh giá, kể cả khi đánh giá đã bị ẩn.
Điểm từ 1 đến 5 sao, nội dung sau khi trim dài 1–1000 ký tự, tối đa 5 ảnh.
GUEST/CUSTOMER xem danh sách đánh giá công khai theo cơ sở hoặc sân; CUSTOMER xem danh sách của chính mình.
Điểm trung bình và tổng số lượt đánh giá được cập nhật trên `facilities`, chỉ tính đánh giá `VISIBLE`.
Tái sử dụng upload ảnh, phản hồi OWNER và kiểm duyệt ADMIN hiện có. Không thay đổi code của hai vai trò đó trong Bước 8.
2. Các file triển khai
Backend (dưới `backend/src/main/java/com/example/backend/`):
`dtos/review/CreateCustomerReviewRequest.java`
`services/CustomerReviewService.java`
`controllers/CustomerReviewController.java`
`services/CustomerReviewQueryService.java`
`controllers/CustomerReviewQueryController.java`
Kiểm thử: `backend/src/test/java/com/example/backend/services/CustomerReviewIntegrationTest.java`.
Frontend (dưới `frontend/src/`):
`services/customerReviewService.js`
`pages/customer/CreateReviewPage.jsx`
`pages/customer/ReviewsPage.jsx`
`components/ui/PublicReviews.jsx`
`pages/public/CourtDetailPage.jsx`
`pages/public/FacilityDetailPage.jsx`
Trang đánh giá của tôi thực tế mang tên `ReviewsPage.jsx`; giữ nguyên route `/account/reviews`. Trang viết đánh giá là `/account/reviews/new/:bookingId`.
3. API
Method	Endpoint	Quyền / chức năng
POST	`/api/v1/reviews`	CUSTOMER tạo đánh giá, 201 khi thành công
GET	`/api/v1/reviews?facilityId=...\&courtId=...\&page=0\&size=10`	Công khai; ít nhất một ID; nếu có cả hai thì sân phải thuộc cơ sở
GET	`/api/v1/facilities/{id}/reviews?page=0\&size=10`	Công khai theo cơ sở; tương thích tài liệu Security Guidelines
GET	`/api/v1/reviews/me?page=0\&size=10`	CUSTOMER, chỉ đánh giá của chính mình
POST	`/api/v1/uploads/image`	API upload dùng chung có sẵn; multipart field `file`
Ví dụ tạo đánh giá (thay bookingId bằng ID thật của đơn đã hoàn thành):
```json
{
  "bookingId": "672a1b2c3d4e5f6071829304",
  "rating": 5,
  "content": "Sân sạch, nhân viên nhiệt tình.",
  "images": \[]
}
```
Nếu có ảnh, upload trước rồi truyền mảng `dbPath` trả về. Sử dụng `content`, không dùng `comment`, để khớp model `Review` và Security Guidelines. Không nhận `customerId`, `facilityId`, `courtId`, `status` từ body làm căn cứ phân quyền; các giá trị này lấy từ người dùng đã xác thực và booking.
API danh sách trả về `success`, `message`, `data` và `meta` (page, size, totalElements, totalPages, hasNext). Sắp xếp `createdAt desc`, `\_id desc`. Trang bắt đầu từ 0, size từ 1 đến 100 (mặc định 10). Component công khai dùng size 5. Public chỉ truy vấn cơ sở `APPROVED`, sân được lọc cụ thể phải `AVAILABLE`, review `VISIBLE`. DTO công khai không trả bookingId, customerId, email, điện thoại, mật khẩu; có tên và avatar, nội dung, ảnh và phản hồi OWNER. API của tôi trả thêm bookingId, bao gồm review bị ẩn.
Mã lỗi chính: 400 `INVALID\_BOOKING\_ID`, `INVALID\_RATING`, `INVALID\_REVIEW\_CONTENT`, `TOO\_MANY\_IMAGES`, `DUPLICATE\_IMAGES`, `INVALID\_REVIEW\_IMAGE`, `REVIEW\_IMAGE\_NOT\_FOUND`, `REVIEW\_FILTER\_REQUIRED`, `INVALID\_REVIEW\_FILTER`, `INVALID\_FACILITY\_COURT`, `INVALID\_PAGINATION`; 401 khi chưa xác thực; 403 khi không có quyền CUSTOMER; 404 `BOOKING\_NOT\_FOUND`, `FACILITY\_NOT\_FOUND`, `COURT\_NOT\_FOUND`; 409 `BOOKING\_NOT\_COMPLETED`, `REVIEW\_ALREADY\_EXISTS`, `REVIEW\_TRANSACTION\_CONFLICT`; 503 `REVIEW\_INDEX\_NOT\_AVAILABLE`, `REVIEW\_RESULT\_UNKNOWN`.
4. MongoDB và tính nhất quán
Dùng các collection `reviews`, `bookings`, `facilities`, `courts`, `users` đã có, không thêm schema. `reviews.bookingId` cần unique index đầy đủ (không sparse/partial). Kiểm tra bằng `db.reviews.getIndexes()`. Nếu thiếu index, phối hợp người quản lý DB để kiểm tra trùng dữ liệu và bổ sung; không xóa dữ liệu để tạo index.
MongoDB Replica Set `rs0` hỗ trợ transaction. `CustomerReviewService` kiểm tra quyền sở hữu booking, trạng thái COMPLETED, đánh giá trùng; insert review VISIBLE và cập nhật `facilities.avgRating`, `facilities.reviewCount` trong cùng transaction. Điểm trung bình làm tròn một chữ số thập phân; chỉ tính các review VISIBLE. Nếu cập nhật cơ sở thất bại thì insert review bị rollback. Unique index bảo vệ khỏi đánh giá trùng ngay cả khi có nhiều request đồng thời. Xung đột transaction được trả lỗi để người dùng kiểm tra/thử lại; nếu kết quả commit chưa xác định thì không mặc định coi là thất bại hay thành công.
Điểm và số lượt trong `facilities` là thống kê toàn cơ sở, không phải riêng từng sân. UI hiển thị rõ phạm vi; số review của sân lấy từ `meta.totalElements` của truy vấn theo courtId.
5. Chạy ứng dụng và kiểm thử
Từ CMD Backend (Windows), dùng database thử nghiệm đã chuẩn bị ở Bước 7, có tài khoản, cơ sở, sân, đơn COMPLETED giả lập và unique index reviews:
```cmd
cd /d C:\\DHSPKT\\126\\NoSQL\\sportbooking-nosql\\backend
set "SPRING\_DATA\_MONGODB\_URI=mongodb://localhost:27017/sportbooking\_it\_expiration\_web?replicaSet=rs0"
set "SPRING\_DATA\_MONGODB\_DATABASE=sportbooking\_it\_expiration\_web"
set "SPRING\_PROFILES\_ACTIVE=demo"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true --sportbooking.booking.expiration.enabled=false"
```
Swagger: `http://localhost:8081/swagger-ui/index.html`.
Frontend:
```cmd
cd /d C:\\DHSPKT\\126\\NoSQL\\sportbooking-nosql\\frontend
npm run dev
```
Kiểm thử trên `http://localhost:5173/account/reviews`, `/account/reviews/new/:bookingId`, `/courts/:id`, `/facilities/:id`. Đăng xuất/đăng nhập lại sau khi đổi DB. Không tạo đơn giả lập hoặc sửa trạng thái booking trên DB chính. Không đưa ảnh upload kiểm thử lên GitHub.
Integration Test (dừng Backend trước nếu cần):
```cmd
set "RUN\_REVIEW\_INTEGRATION\_TESTS=true"
mvnw.cmd -o "-Dtest=CustomerReviewIntegrationTest" test
set "RUN\_REVIEW\_INTEGRATION\_TESTS="
```
17 test đã có trong repository: tạo hợp lệ; sai chủ sở hữu; chưa hoàn thành; trùng booking; rating; nội dung; ảnh không hợp lệ; ảnh hợp lệ; tạo đồng thời; rollback cập nhật cơ sở; thống kê VISIBLE; public chỉ VISIBLE; cách ly CUSTOMER; lọc và phân trang; tham số sai; chưa xác thực/OWNER-only; thiếu unique index. Test dùng DB mới `sportbooking\_it\_review\_<UUID>` và dọn đúng DB theo tiền tố/UUID, dùng thư mục ảnh tạm và mock AuthHelper. Không kiểm thử HTTP/JWT trực tiếp. Kết quả kỳ vọng: 17 test, 0 failures/errors/skipped. Người phụ trách xác nhận test và kiểm thử thủ công các commit trước đã thành công; chưa đính kèm log Maven/ESLint chi tiết.
Frontend lint/build:
```cmd
npx eslint src/services/customerReviewService.js src/pages/customer/CreateReviewPage.jsx src/pages/customer/ReviewsPage.jsx src/components/ui/PublicReviews.jsx src/pages/public/CourtDetailPage.jsx src/pages/public/FacilityDetailPage.jsx
npm run build
```
Kiểm tra luồng viết đánh giá, ảnh, không gửi trùng, đánh giá của tôi, làm mới, phân trang, xem công khai không đăng nhập, hiển thị thống kê toàn cơ sở và không ảnh hưởng chọn khung giờ.
6. Tích hợp OWNER và ADMIN (kiểm thử tuần tự)
Trên DB kiểm thử, đăng nhập CUSTOMER gửi review hoặc lấy review đã tạo; lấy `id` của review (không dùng bookingId). Đăng nhập OWNER sở hữu cơ sở, dùng `GET /api/v1/owner/reviews`, sau đó `POST /api/v1/owner/reviews/{id}/reply` với body `{"content":"Cảm ơn bạn đã đánh giá!"}`. CUSTOMER/GUEST tải lại danh sách để kiểm tra `ownerReply`.
Đăng nhập ADMIN, gọi `PATCH /api/v1/admin/reviews/{id}/hide`; public không còn review, CUSTOMER vẫn xem được với status HIDDEN. Kiểm tra thống kê bằng `db.facilities.findOne({\_id:ObjectId("ID\_CO\_SO")},{avgRating:1,reviewCount:1})`. Gọi `PATCH /api/v1/admin/reviews/{id}/restore` để khôi phục; tải lại trang và so sánh thống kê. Nếu dùng API `PATCH /api/v1/admin/reviews/{id}/status`, body là `{"status":"HIDDEN"}` hoặc `{"status":"VISIBLE"}`. Các endpoint này có sẵn, không phải code mới của CUSTOMER. Kết quả tích hợp này cần được người kiểm thử xác nhận, không coi là đã PASS chỉ vì có code.
7. Giới hạn và lưu ý cho nhóm
Giới hạn 5 ảnh/đánh giá, 5 MB/ảnh, 1000 ký tự là lựa chọn triển khai cho đồ án. CUSTOMER service kiểm tra tên file đúng mẫu upload, đường dẫn cục bộ `/uploads/`, không trùng, tồn tại và không chấp nhận symlink trực tiếp tới file. API upload dùng chung hiện chưa ràng buộc người sở hữu file, chưa xác minh đầy đủ nội dung nhị phân; cần tăng cường xác thực, quyền sở hữu, kiểm tra nội dung ảnh, giới hạn tần suất, dọn file rác trước khi triển khai thực tế. Bỏ ảnh khỏi form không xóa file vật lý đã upload.
ADMIN service hiện cập nhật trạng thái rồi tính lại thống kê theo các thao tác riêng; chưa dùng chung transaction với CUSTOMER. Có nguy cơ số liệu không nhất quán nếu hai vai trò ghi đồng thời. OWNER reply cũng sử dụng save toàn document. Cần phối hợp Nhật/Văn Lý để cập nhật trường riêng và thống nhất transaction; Bước 8 chưa chỉnh sửa nghiệp vụ của hai thành viên đó.
Phân công yêu cầu tạo và xem review; Security Guidelines còn liệt kê PATCH/DELETE review của chính mình. Hai API sửa/xóa và policy kiểm duyệt/chống spam nâng cao chưa triển khai trong Bước 8; cần xác nhận phạm vi với trưởng nhóm.
UI kiểm tra quyền và trạng thái để hỗ trợ người dùng; Backend là nguồn quyết định cuối cùng. Nút viết đánh giá trong lịch sử vẫn có thể xuất hiện đối với booking đã đánh giá; Backend chặn lần gửi tiếp theo.
Database chính không được dùng cho automated test; scheduler hết hạn vẫn tắt mặc định theo Bước 7. Các chức năng thanh toán chỉ demo, không xử lý tiền thật.
8. Khôi phục môi trường và Pull Request
Dừng Backend, sau đó trong CMD Backend:
```cmd
set "SPRING\_DATA\_MONGODB\_URI=mongodb://localhost:27017/sportbooking\_db?replicaSet=rs0"
set "SPRING\_DATA\_MONGODB\_DATABASE=sportbooking\_db"
set "SPRING\_PROFILES\_ACTIVE=demo"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.payment.demo-enabled=true --sportbooking.booking.expiration.enabled=false"
```
Đăng xuất và đăng nhập lại. Không xóa DB kiểm thử. Chỉ stage các file cần thiết, không stage ảnh upload thử.
PR: base `feat/booking-hold-expiration`, compare `feat/customer-reviews`. Chờ