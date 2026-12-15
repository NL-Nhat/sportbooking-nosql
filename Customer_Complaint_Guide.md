Hướng dẫn chức năng khiếu nại đơn đặt sân — Bước 9
Dự án: SportBooking NoSQL
Phụ trách: Nguyễn Trọng Nhân — GUEST/CUSTOMER
Nhánh: `feat/customer-complaints`
Nhánh cơ sở: `feat/customer-reviews`
Pull Request: #47
1. Phạm vi
CUSTOMER gửi khiếu nại cho booking của chính mình, đính kèm ảnh minh chứng, xem danh sách, lọc trạng thái và xem chi tiết phản hồi/kết quả xử lý. Không giới hạn booking phải COMPLETED; có thể gửi nhiều khiếu nại cho một booking. Khiếu nại mới có trạng thái OPEN. OWNER và ADMIN sử dụng các API có sẵn; không sửa nghiệp vụ của hai vai trò này trong Bước 9.
2. Các file triển khai
Backend (`backend/src/main/java/com/example/backend/`):
`dtos/complaint/CreateCustomerComplaintRequest.java`
`services/CustomerComplaintService.java`
`controllers/CustomerComplaintController.java`
`services/CustomerComplaintQueryService.java`
`controllers/CustomerComplaintQueryController.java`
Kiểm thử: `backend/src/test/java/com/example/backend/services/CustomerComplaintIntegrationTest.java`.
Frontend (`frontend/src/`):
`services/customerComplaintService.js`
`pages/customer/CreateComplaintPage.jsx`
`pages/customer/ComplaintsPage.jsx`
`pages/customer/ComplaintDetailPage.jsx`
3. API và phân quyền
Method	Endpoint	Mô tả
POST	`/api/v1/complaints`	CUSTOMER tạo khiếu nại; HTTP 201
GET	`/api/v1/complaints/me`	CUSTOMER xem danh sách của chính mình; HTTP 200
GET	`/api/v1/complaints/{id}`	CUSTOMER xem chi tiết của chính mình; HTTP 200
POST	`/api/v1/uploads/image`	Upload dùng chung; multipart field `file`
GET	`/api/v1/owner/complaints`	OWNER xem khiếu nại thuộc cơ sở mình
POST	`/api/v1/owner/complaints/{id}/respond`	OWNER giải trình
POST	`/api/v1/admin/complaints/{id}/resolve`	ADMIN cập nhật kết quả xử lý
Ví dụ body tạo khiếu nại (thay bookingId bằng ID thật của booking thuộc CUSTOMER):
```json
{
  "bookingId": "0dedc895961b6def5ae58b74",
  "subject": "Khiếu nại về chất lượng sân",
  "content": "Hệ thống chiếu sáng chưa đảm bảo.",
  "images": []
}
```
Upload ảnh trước, lấy `dbPath` thật và truyền vào `images`. Không nhận userId, facilityId, status hoặc phản hồi từ khách hàng để xác định quyền. Backend lấy userId từ xác thực và facilityId từ booking. Tiêu đề sau trim 1–150 ký tự; nội dung 1–2000 ký tự; tối đa 5 ảnh, không trùng. UI/uploader giới hạn 5 MB mỗi ảnh, định dạng JPG/JPEG/PNG/WEBP/GIF. Service kiểm tra đường dẫn đúng mẫu `/uploads/<timestamp>_<randomId>_<fileName>`, tối đa 255 ký tự, file tồn tại trong thư mục upload và không phải symlink trực tiếp.
Danh sách: `GET /api/v1/complaints/me?status=ALL&page=0&size=10`. Bộ lọc ALL hoặc OPEN, IN_PROGRESS, RESOLVED, REJECTED, CLOSED. Page từ 0 đến 100000, size 1–100. Sắp xếp `createdAt desc`, `_id desc`. Response gồm `success`, `message`, `data`, `meta` (page, size, totalElements, totalPages, hasNext). Chi tiết sử dụng ID khiếu nại, không dùng bookingId. DTO đọc trả thông tin booking/cơ sở, nội dung, ảnh, trạng thái, thời gian, `response` và `adminResolution` nếu có; không trả ID nhân viên xử lý, email hoặc số điện thoại của người khác. Truy vấn bookingCode được giới hạn theo customerId.
Mã lỗi chính:
400: `INVALID_BOOKING_ID`, `INVALID_COMPLAINT_SUBJECT`, `INVALID_COMPLAINT_CONTENT`, `TOO_MANY_IMAGES`, `DUPLICATE_IMAGES`, `INVALID_COMPLAINT_IMAGE`, `COMPLAINT_IMAGE_NOT_FOUND`, `INVALID_STATUS`, `INVALID_PAGINATION`, `INVALID_COMPLAINT_ID`.
401: chưa xác thực.
403: `FORBIDDEN_CUSTOMER_ONLY` khi tài khoản không có quyền CUSTOMER (hoặc lỗi phân quyền từ lớp xác thực).
404: `BOOKING_NOT_FOUND`, `FACILITY_NOT_FOUND`, `COMPLAINT_NOT_FOUND`. Booking/khiếu nại thuộc người khác không được truy cập.
4. MongoDB
Dùng collection `complaints` hiện có, không thêm schema. Liên kết `userId`, `bookingId`, `facilityId` dạng ObjectId. Lưu subject, content, images, status, createdAt, updatedAt; response/adminResolution do luồng xử lý hiện có cập nhật. Tạo khiếu nại chỉ insert một document, không ghi vào booking hay payment, không cần transaction đa document. Các compound index theo Model: userId + createdAt, facilityId + status, status + createdAt. Kiểm tra index bằng `db.complaints.getIndexes()`; không tự xóa dữ liệu hoặc thay đổi index DB chính.
5. Chạy ứng dụng trên database thử nghiệm
CMD Backend (Windows):
```cmd
cd /d C:\DHSPKT\126\NoSQL\sportbooking-nosql\backend
set "SPRING_DATA_MONGODB_URI=mongodb://localhost:27017/sportbooking_it_expiration_web?replicaSet=rs0"
set "SPRING_DATA_MONGODB_DATABASE=sportbooking_it_expiration_web"
mvnw.cmd -o spring-boot:run "-Dspring-boot.run.arguments=--sportbooking.booking.expiration.enabled=false"
```
Database này cần có tài khoản CUSTOMER, OWNER, ADMIN, cơ sở, sân và booking liên quan đã được chuẩn bị trong các bước trước. Không reseed hoặc xóa DB chính. Swagger: http://localhost:8081/swagger-ui/index.html.
CMD Frontend:
```cmd
cd /d C:\DHSPKT\126\NoSQL\sportbooking-nosql\frontend
npx eslint src/services/customerComplaintService.js src/pages/customer/CreateComplaintPage.jsx src/pages/customer/ComplaintsPage.jsx src/pages/customer/ComplaintDetailPage.jsx
npm run build
npm run dev
```
Routes: `/account/complaints/new`, `/account/complaints`, `/account/complaints/:id`. Đăng nhập CUSTOMER và chọn booking của chính mình. Trang tạo gửi API thật; trang danh sách lọc, phân trang và làm mới; trang chi tiết có ảnh, phản hồi mới nhất, quyết định Admin và liên kết booking nếu có. Không gửi lại yêu cầu khi chưa xác định kết quả tạo; kiểm tra danh sách trước.
6. Integration Test
Dừng Backend nếu đang chạy để kiểm thử thuận tiện. MongoDB local rs0 phải hoạt động.
```cmd
cd /d C:\DHSPKT\126\NoSQL\sportbooking-nosql\backend
set "RUN_COMPLAINT_INTEGRATION_TESTS=true"
mvnw.cmd -o "-Dtest=CustomerComplaintIntegrationTest" test
set "RUN_COMPLAINT_INTEGRATION_TESTS="
```
16 test đã có trong repository:
Mã	Nội dung
IT01	Tạo khiếu nại hợp lệ
IT02	Tạo kèm ảnh
IT03	Từ chối booking người khác
IT04	Booking ID sai hoặc không tồn tại
IT05	Cơ sở không tồn tại
IT06	Giới hạn tiêu đề
IT07	Giới hạn nội dung
IT08	Đường dẫn ảnh sai hoặc file không tồn tại
IT09	Ảnh trùng hoặc vượt số lượng
IT10	Nhiều khiếu nại cùng booking và booking chưa COMPLETED
IT11	Chỉ đọc danh sách của mình
IT12	Lọc, sắp xếp, phân trang

IT13	Chi tiết của mình và từ chối truy cập chéo
IT14	Đọc phản hồi và kết quả Admin
IT15	Tham số truy vấn sai
IT16	Chưa xác thực và OWNER-only
Kết quả kỳ vọng: 16 tests, 0 failures, 0 errors, 0 skipped. Test dùng MongoDB thật, database ngẫu nhiên `sportbooking_it_complaint_<UUID>`, thư mục ảnh tạm, mock AuthHelper và dữ liệu phản hồi. Chỉ drop database do test tạo với tên khớp tiền tố/UUID. Không kiểm thử trực tiếp HTTP/JWT hoặc gọi thật OWNER/ADMIN trong bộ test này. Người phụ trách xác nhận chạy thành công; chưa đính kèm log Maven chi tiết.
7. Kiểm thử liên thông
CUSTOMER đăng nhập website, tạo khiếu nại cho booking của chính mình tại cơ sở do OWNER thử nghiệm sở hữu, kèm ảnh nếu cần. Kiểm tra OPEN, sao chép ID khiếu nại.
Swagger: đăng nhập/Authorize OWNER, GET `/api/v1/owner/complaints?status=OPEN`, tìm cùng ID. POST `/api/v1/owner/complaints/{id}/respond` với body:
```json
{"content":"Chúng tôi đã tiếp nhận và sẽ kiểm tra hệ thống chiếu sáng."}
```
CUSTOMER mở lại chi tiết và bấm Làm mới: IN_PROGRESS, phản hồi vừa gửi.
Swagger: thay token ADMIN, POST `/api/v1/admin/complaints/{id}/resolve`:
```json
{
  "status": "RESOLVED",
  "decision": "Chấp thuận khiếu nại",
  "note": "Đã xác minh và yêu cầu chủ sân khắc phục hệ thống chiếu sáng."
}
```
CUSTOMER làm mới trang chi tiết: RESOLVED và kết quả Admin. Lọc RESOLVED trong danh sách.
Kiểm tra MongoDB bằng đúng ID khiếu nại vừa tạo (không dùng bookingId):
```javascript
use sportbooking_it_expiration_web
// Thay ID dưới đây bằng ID khiếu nại thực tế nếu kiểm thử lại.
db.complaints.findOne({_id: ObjectId("6b1f7f7f440b87a0d260790b")})
```
Kiểm tra status, response, adminResolution, resolvedBy, resolvedAt. Có thể kiểm tra notification type COMPLAINT/referenceId tương ứng do Admin service hiện có tạo cho CUSTOMER và OWNER.
Người phụ trách xác nhận luồng gửi khiếu nại, OWNER phản hồi, CUSTOMER xem phản hồi, ADMIN xử lý và CUSTOMER xem kết quả đã hoạt động. Chưa đính kèm log đầy đủ cho từng bước hoặc xác nhận độc lập kết quả MongoDB cuối cùng.
8. Giới hạn và nội dung cần review
Model chỉ lưu phản hồi mới nhất, không có lịch sử trạng thái/phản hồi đầy đủ. Admin hiện ghi đè response khi xử lý, đồng thời lưu adminResolution; UI hiển thị phản hồi chung và kết quả Admin, tránh hiển thị trùng nội dung/thời gian. Không gọi response là phản hồi OWNER nếu không xác định được người gửi.
OWNER/ADMIN hiện save toàn document; có nguy cơ ghi đè khi xử lý đồng thời. Không sửa code hai thành viên trong Bước 9; cần thống nhất cách cập nhật có điều kiện, lịch sử và phân quyền trạng thái nếu mở rộng.
Uploader dùng chung chưa xác minh đầy đủ nội dung file và quyền sở hữu từng file. Bỏ ảnh khỏi form không xóa file vật lý; cần xử lý file rác và bảo mật upload khi triển khai thực tế.
Chưa có idempotency/rate limit riêng cho khiếu nại; khóa nút gửi chỉ hạn chế gửi lặp trên UI. Không thêm yêu cầu duy nhất cho mỗi booking khi phân công không quy định.
Chưa triển khai chat, sửa/xóa/đóng khiếu nại bởi CUSTOMER hoặc thông báo khi tạo mới. Admin resolution sử dụng NotificationService có sẵn. Không tự động xử lý hoàn tiền khi giải quyết khiếu nại.
Kiểm thử liên thông trên DB thử nghiệm; chưa chạy kiểm thử hồi quy toàn bộ hệ thống sau merge. Không commit ảnh minh chứng thử nghiệm, token hoặc dữ liệu tài khoản.