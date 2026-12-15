package com.example.backend.services;

import com.example.backend.dtos.complaint.CreateCustomerComplaintRequest;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.models.embedded.AdminResolution;
import com.example.backend.models.embedded.ComplaintResponse;
import com.example.backend.security.AuthHelper;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RUN_COMPLAINT_INTEGRATION_TESTS", matches = "true")
class CustomerComplaintIntegrationTest {
    private static final String CUSTOMER_ID = "690400000000000000000001";
    private static final String OTHER_ID = "690400000000000000000002";
    private static final String OWNER_ID = "690400000000000000000003";
    private static final String ADMIN_ID = "690400000000000000000004";
    private static final String FACILITY_ID = "690400000000000000000005";
    private static final String COURT_ID = "690400000000000000000006";
    private static final String CUSTOMER_TOKEN = "Bearer customer-it-token";
    private static final String OTHER_TOKEN = "Bearer other-it-token";
    private static final String OWNER_TOKEN = "Bearer owner-it-token";
    private static final String IMAGE = "/uploads/1797220800000_a1b2c3_test.png";

    @TempDir
    Path uploadDir;

    private MongoClient mongoClient;
    private MongoTemplate mongoTemplate;
    private String databaseName;
    private CustomerComplaintService complaintService;
    private CustomerComplaintQueryService queryService;

    @BeforeEach
    void setUp() {
        databaseName = "sportbooking_it_complaint_"
                + UUID.randomUUID().toString().replace("-", "");
        mongoClient = MongoClients.create(
                "mongodb://localhost:27017/?replicaSet=rs0&serverSelectionTimeoutMS=5000");
        var factory = new SimpleMongoClientDatabaseFactory(mongoClient, databaseName);
        mongoTemplate = new MongoTemplate(factory);
        mongoTemplate.createCollection(Booking.class);
        mongoTemplate.createCollection(Complaint.class);
        mongoTemplate.createCollection(Facility.class);

        mongoTemplate.insert(Facility.builder().id(FACILITY_ID)
                .ownerId(OWNER_ID).name("Co so kiem thu").status("APPROVED").build());

        // Xac thuc gia lap, doc/ghi MongoDB that.
        AuthHelper authHelper = mock(AuthHelper.class);
        when(authHelper.authenticateCustomer(CUSTOMER_TOKEN)).thenReturn(user(CUSTOMER_ID, "CUSTOMER"));
        when(authHelper.authenticateCustomer(OTHER_TOKEN)).thenReturn(user(OTHER_ID, "CUSTOMER"));
        when(authHelper.authenticateCustomer(OWNER_TOKEN)).thenReturn(user(OWNER_ID, "OWNER"));
        when(authHelper.authenticateCustomer(null)).thenThrow(new AppException(
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chua dang nhap"));

        FileUploadService uploadService = mock(FileUploadService.class);
        when(uploadService.resolveFrontendPublicUploadsDir()).thenReturn(uploadDir);
        complaintService = new CustomerComplaintService(authHelper, mongoTemplate, uploadService);
        queryService = new CustomerComplaintQueryService(mongoTemplate, authHelper);
    }

    @AfterEach
    void tearDown() {
        if (mongoClient != null) {
            try {
                // Tuyet doi khong xoa database chinh hoac database test website.
                if (databaseName != null && databaseName.matches("sportbooking_it_complaint_[0-9a-f]{32}")) {
                    mongoClient.getDatabase(databaseName).drop();
                }
            } finally {
                mongoClient.close();
            }
        }
    }

    private User user(String id, String role) {
        return User.builder().id(id).roles(List.of(role)).status("ACTIVE").build();
    }

    private String booking(String customerId, String status) {
        String id = new ObjectId().toHexString();
        mongoTemplate.insert(Booking.builder().id(id).bookingCode("IT-" + id)
                .customerId(customerId).facilityId(FACILITY_ID).courtId(COURT_ID)
                .status(status).createdAt(Instant.now()).build());
        return id;
    }

    private CreateCustomerComplaintRequest request(String bookingId) {
        return new CreateCustomerComplaintRequest(bookingId, "Chat luong san", "Can kiem tra mat san", List.of());
    }

    private Complaint create(String token, String bookingId) {
        return complaintService.createComplaint(token, request(bookingId));
    }

    private void assertError(HttpStatus status, String code, Runnable action) {
        AppException ex = assertThrows(AppException.class, action::run);
        assertEquals(status, ex.getStatus());
        assertEquals(code, ex.getErrorCode());
    }

    private long count() {
        return mongoTemplate.count(new Query(), Complaint.class);
    }

    private void update(String id, Update update) {
        assertEquals(1L, mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)),
                update, Complaint.class).getMatchedCount());
    }

    @Test
    void it01_createValidComplaint() {
        String bookingId = booking(CUSTOMER_ID, "COMPLETED");
        Complaint c = complaintService.createComplaint(CUSTOMER_TOKEN,
                new CreateCustomerComplaintRequest(bookingId, "  Tieu de  ", "  Noi dung  ", null));
        assertNotNull(c.getId());
        Complaint saved = mongoTemplate.findById(c.getId(), Complaint.class);
        assertNotNull(saved);
        assertEquals(CUSTOMER_ID, saved.getUserId());
        assertEquals(bookingId, saved.getBookingId());
        assertEquals(FACILITY_ID, saved.getFacilityId());
        assertEquals("OPEN", saved.getStatus());
        assertEquals("Tieu de", saved.getSubject());
        assertEquals("Noi dung", saved.getContent());
        assertEquals(List.of(), saved.getImages());
        assertNull(saved.getResponse());
        assertNull(saved.getAdminResolution());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
        assertEquals(1L, count());
    }

    @Test
    void it02_createWithImage() throws Exception {
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j9ioAAAAASUVORK5CYII=");
        Files.write(uploadDir.resolve(IMAGE.substring("/uploads/".length())), png);
        String id = booking(CUSTOMER_ID, "COMPLETED");
        Complaint c = complaintService.createComplaint(CUSTOMER_TOKEN,
                new CreateCustomerComplaintRequest(id, "Tieu de", "Noi dung", List.of(IMAGE)));
        assertEquals(List.of(IMAGE), mongoTemplate.findById(c.getId(), Complaint.class).getImages());
        assertEquals(List.of(IMAGE), queryService.getMyComplaintDetail(CUSTOMER_TOKEN, c.getId()).images());
        assertEquals(1L, count());
    }

    @Test
    void it03_rejectOtherCustomerBooking() {
        String id = booking(OTHER_ID, "COMPLETED");
        assertError(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", () -> create(CUSTOMER_TOKEN, id));
        assertEquals(0L, count());
    }

    @Test
    void it04_rejectInvalidOrMissingBooking() {
        assertError(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_ID", () -> create(CUSTOMER_TOKEN, "abc"));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_ID", () -> create(CUSTOMER_TOKEN, null));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_ID", () -> complaintService.createComplaint(CUSTOMER_TOKEN, null));
        assertError(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", () -> create(CUSTOMER_TOKEN, new ObjectId().toHexString()));
        assertEquals(0L, count());
    }

    @Test
    void it05_rejectMissingFacility() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        mongoTemplate.remove(Query.query(Criteria.where("_id").is(FACILITY_ID)), Facility.class);
        assertError(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", () -> create(CUSTOMER_TOKEN, id));
        assertEquals(0L, count());
    }

    @Test
    void it06_validateSubject() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        for (String subject : new String[]{null, "", "   ", "a".repeat(151)}) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_SUBJECT", () -> complaintService.createComplaint(
                    CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, subject, "Noi dung", List.of())));
        }
        assertEquals(0L, count());
        assertEquals(150, complaintService.createComplaint(CUSTOMER_TOKEN,
                new CreateCustomerComplaintRequest(id, "a".repeat(150), "Noi dung", List.of())).getSubject().length());
    }

    @Test
    void it07_validateContent() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        for (String content : new String[]{null, "", "   ", "a".repeat(2001)}) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_CONTENT", () -> complaintService.createComplaint(
                    CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, "Tieu de", content, List.of())));
        }
        assertEquals(0L, count());
        assertEquals(2000, complaintService.createComplaint(CUSTOMER_TOKEN,
                new CreateCustomerComplaintRequest(id, "Tieu de", "a".repeat(2000), List.of())).getContent().length());
    }

    @Test
    void it08_rejectInvalidImagePaths() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        for (String image : List.of("https://example.test/a.jpg", "/uploads/../a.jpg", "/uploads/a.exe")) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_IMAGE", () -> complaintService.createComplaint(
                    CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, "Tieu de", "Noi dung", List.of(image))));
        }
        assertError(HttpStatus.BAD_REQUEST, "COMPLAINT_IMAGE_NOT_FOUND", () -> complaintService.createComplaint(
                CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, "Tieu de", "Noi dung", List.of(IMAGE))));
        assertEquals(0L, count());
    }

    @Test
    void it09_rejectDuplicateOrTooManyImages() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        assertError(HttpStatus.BAD_REQUEST, "DUPLICATE_IMAGES", () -> complaintService.createComplaint(
                CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, "Tieu de", "Noi dung", List.of(IMAGE, IMAGE))));
        List<String> sixImages = List.of("a", "b", "c", "d", "e", "f");
        assertError(HttpStatus.BAD_REQUEST, "TOO_MANY_IMAGES", () -> complaintService.createComplaint(
                CUSTOMER_TOKEN, new CreateCustomerComplaintRequest(id, "Tieu de", "Noi dung", sixImages)));
        assertEquals(0L, count());
    }

    @Test
    void it10_allowMultipleComplaintsAndNonCompletedBooking() {
        String id = booking(CUSTOMER_ID, "EXPIRED");
        Complaint first = create(CUSTOMER_TOKEN, id);
        Complaint second = create(CUSTOMER_TOKEN, id);
        assertNotEquals(first.getId(), second.getId());
        assertEquals(2L, count());
    }

    @Test
    void it11_listOnlyOwnComplaints() {
        Complaint own = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED"));
        Complaint other = create(OTHER_TOKEN, booking(OTHER_ID, "COMPLETED"));
        var result = queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 0, 10);
        assertTrue(result.isSuccess());
        assertEquals(List.of(own.getId()), result.getData().stream().map(v -> v.id()).toList());
        assertEquals(1L, ((PageMeta) result.getMeta()).getTotalElements());
        assertEquals(other.getId(), queryService.getMyComplaints(OTHER_TOKEN, "ALL", 0, 10).getData().get(0).id());
    }

    @Test
    void it12_filterSortAndPaginate() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        Complaint first = create(CUSTOMER_TOKEN, id);
        Complaint second = create(CUSTOMER_TOKEN, id);
        Complaint third = create(CUSTOMER_TOKEN, id);
        Instant now = Instant.now();
        update(first.getId(), new Update().set("createdAt", now.minusSeconds(20)));
        update(second.getId(), new Update().set("createdAt", now.minusSeconds(10)).set("status", "RESOLVED"));
        update(third.getId(), new Update().set("createdAt", now));
        var page0 = queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 0, 2);
        var page1 = queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 1, 2);
        assertEquals(List.of(third.getId(), second.getId()), page0.getData().stream().map(v -> v.id()).toList());
        assertEquals(List.of(first.getId()), page1.getData().stream().map(v -> v.id()).toList());
        PageMeta meta0 = (PageMeta) page0.getMeta();
        assertEquals(3L, meta0.getTotalElements());
        assertEquals(2, meta0.getTotalPages());
        assertTrue(meta0.isHasNext());
        assertFalse(((PageMeta) page1.getMeta()).isHasNext());
        assertEquals(List.of(second.getId()), queryService.getMyComplaints(CUSTOMER_TOKEN, "resolved", 0, 10)
                .getData().stream().map(v -> v.id()).toList());
        assertTrue(queryService.getMyComplaints(CUSTOMER_TOKEN, "CLOSED", 0, 10).getData().isEmpty());
    }

    @Test
    void it13_getOwnDetailAndRejectOtherCustomer() {
        String id = booking(CUSTOMER_ID, "COMPLETED");
        Complaint c = create(CUSTOMER_TOKEN, id);
        var detail = queryService.getMyComplaintDetail(CUSTOMER_TOKEN, c.getId());
        assertEquals(c.getId(), detail.id());
        assertEquals(id, detail.bookingId());
        assertEquals("IT-" + id, detail.bookingCode());
        assertEquals(FACILITY_ID, detail.facilityId());
        assertEquals("Co so kiem thu", detail.facilityName());
        assertEquals("OPEN", detail.status());
        assertEquals("Can kiem tra mat san", detail.content());
        assertError(HttpStatus.NOT_FOUND, "COMPLAINT_NOT_FOUND", () -> queryService.getMyComplaintDetail(OTHER_TOKEN, c.getId()));
    }

    @Test
    void it14_readResponseAndAdminResolution() {
        Complaint c = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED"));
        Instant now = Instant.ofEpochMilli(System.currentTimeMillis());
        // Gia lap du lieu da duoc OWNER va ADMIN cap nhat.
        update(c.getId(), new Update().set("status", "IN_PROGRESS")
                .set("response", ComplaintResponse.builder().content("Chu san da tiep nhan")
                        .respondedBy(OWNER_ID).respondedAt(now).build()));
        var progress = queryService.getMyComplaintDetail(CUSTOMER_TOKEN, c.getId());
        assertEquals("IN_PROGRESS", progress.status());
        assertEquals("Chu san da tiep nhan", progress.response().content());
        assertEquals(now, progress.response().respondedAt());
        assertNull(progress.adminResolution());
        update(c.getId(), new Update().set("status", "RESOLVED")
                .set("response", ComplaintResponse.builder().content("Ket luan xu ly")
                        .respondedBy(ADMIN_ID).respondedAt(now).build())
                .set("adminResolution", AdminResolution.builder().resolvedBy(ADMIN_ID)
                        .decision("Chap nhan").note("Ket luan xu ly").resolvedAt(now).build()));
        var resolved = queryService.getMyComplaintDetail(CUSTOMER_TOKEN, c.getId());
        assertEquals("RESOLVED", resolved.status());
        assertEquals("Ket luan xu ly", resolved.response().content());
        assertEquals("Chap nhan", resolved.adminResolution().decision());
        assertEquals("Ket luan xu ly", resolved.adminResolution().note());
        assertEquals(now, resolved.adminResolution().resolvedAt());
    }

    @Test
    void it15_rejectInvalidQueryParameters() {
        assertError(HttpStatus.BAD_REQUEST, "INVALID_STATUS", () -> queryService.getMyComplaints(CUSTOMER_TOKEN, "ABC", 0, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", -1, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 100001, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 0, 0));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getMyComplaints(CUSTOMER_TOKEN, "ALL", 0, 101));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_ID", () -> queryService.getMyComplaintDetail(CUSTOMER_TOKEN, "abc"));
        assertError(HttpStatus.NOT_FOUND, "COMPLAINT_NOT_FOUND", () -> queryService.getMyComplaintDetail(CUSTOMER_TOKEN, new ObjectId().toHexString()));
    }

    @Test
    void it16_rejectUnauthorizedAndOwnerOnly() {
        String bookingId = booking(CUSTOMER_ID, "COMPLETED");
        String complaintId = new ObjectId().toHexString();
        assertError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", () -> create(null, bookingId));
        assertError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", () -> queryService.getMyComplaints(null, "ALL", 0, 10));
        assertError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", () -> queryService.getMyComplaintDetail(null, complaintId));
        assertError(HttpStatus.FORBIDDEN, "FORBIDDEN_CUSTOMER_ONLY", () -> create(OWNER_TOKEN, bookingId));
        assertError(HttpStatus.FORBIDDEN, "FORBIDDEN_CUSTOMER_ONLY", () -> queryService.getMyComplaints(OWNER_TOKEN, "ALL", 0, 10));
        assertError(HttpStatus.FORBIDDEN, "FORBIDDEN_CUSTOMER_ONLY", () -> queryService.getMyComplaintDetail(OWNER_TOKEN, complaintId));
        assertEquals(0L, count());
    }
}
