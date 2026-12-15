package com.example.backend.services;

import com.example.backend.dtos.review.CreateCustomerReviewRequest;
import com.example.backend.dtos.response.PageMeta;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Court;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.models.embedded.OwnerReply;
import com.example.backend.security.AuthHelper;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import org.bson.Document;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RUN_REVIEW_INTEGRATION_TESTS", matches = "true")
class CustomerReviewIntegrationTest {

    private static final String CUSTOMER_ID = "690300000000000000000001";
    private static final String OTHER_ID = "690300000000000000000002";
    private static final String OWNER_ID = "690300000000000000000003";
    private static final String FACILITY_ID = "690300000000000000000004";
    private static final String COURT_ID = "690300000000000000000005";
    private static final String OTHER_COURT_ID = "690300000000000000000006";
    private static final String CUSTOMER_TOKEN = "Bearer customer-it-token";
    private static final String OTHER_TOKEN = "Bearer other-it-token";
    private static final String OWNER_TOKEN = "Bearer owner-it-token";

    @TempDir
    Path uploadDir;

    private MongoClient mongoClient;
    private MongoTemplate mongoTemplate;
    private String databaseName;
    private CustomerReviewService reviewService;
    private CustomerReviewQueryService queryService;

    @BeforeEach
    void setUp() {
        databaseName = "sportbooking_it_review_"
                + UUID.randomUUID().toString().replace("-", "");
        mongoClient = MongoClients.create(
                "mongodb://localhost:27017/?replicaSet=rs0&serverSelectionTimeoutMS=5000");
        var factory = new SimpleMongoClientDatabaseFactory(mongoClient, databaseName);
        mongoTemplate = new MongoTemplate(factory);

        // Tao collection va index truoc khi mo transaction.
        mongoTemplate.createCollection(Booking.class);
        mongoTemplate.createCollection(Review.class);
        mongoTemplate.createCollection(Facility.class);
        mongoTemplate.createCollection(Court.class);
        mongoTemplate.createCollection(User.class);
        mongoTemplate.getCollection("reviews").createIndex(
                Indexes.ascending("bookingId"), new IndexOptions().unique(true));

        User customer = user(CUSTOMER_ID, "Khach hang A", "CUSTOMER");
        User other = user(OTHER_ID, "Khach hang B", "CUSTOMER");
        User owner = user(OWNER_ID, "Chu san", "OWNER");
        mongoTemplate.insert(customer);
        mongoTemplate.insert(other);
        mongoTemplate.insert(owner);

        mongoTemplate.insert(Facility.builder().id(FACILITY_ID)
                .ownerId(OWNER_ID).name("Co so kiem thu").status("APPROVED")
                .avgRating(0.0).reviewCount(0).build());
        mongoTemplate.insert(Court.builder().id(COURT_ID).facilityId(FACILITY_ID)
                .name("San A").status("AVAILABLE").build());
        mongoTemplate.insert(Court.builder().id(OTHER_COURT_ID).facilityId(FACILITY_ID)
                .name("San B").status("AVAILABLE").build());

        // Mock xac thuc; cac thao tac MongoDB la that.
        AuthHelper authHelper = mock(AuthHelper.class);
        when(authHelper.authenticateCustomer(CUSTOMER_TOKEN)).thenReturn(customer);
        when(authHelper.authenticateCustomer(OTHER_TOKEN)).thenReturn(other);
        when(authHelper.authenticateCustomer(OWNER_TOKEN)).thenReturn(owner);
        when(authHelper.authenticateCustomer(null)).thenThrow(new AppException(
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chua dang nhap"));
        FileUploadService uploadService = mock(FileUploadService.class);
        when(uploadService.resolveFrontendPublicUploadsDir()).thenReturn(uploadDir);
        reviewService = new CustomerReviewService(authHelper, mongoTemplate, factory, uploadService);
        queryService = new CustomerReviewQueryService(mongoTemplate, authHelper);
    }

    @AfterEach
    void tearDown() {
        if (mongoClient != null) {
            try {
                // Chi xoa database ngau nhien do test tao ra.
                if (databaseName != null && databaseName.matches("sportbooking_it_review_[0-9a-f]{32}")) {
                    mongoClient.getDatabase(databaseName).drop();
                }
            } finally {
                mongoClient.close();
            }
        }
    }

    private User user(String id, String name, String role) {
        return User.builder().id(id).fullName(name).email(id + "@example.test")
                .status("ACTIVE").roles(List.of(role)).build();
    }

    private String booking(String customerId, String status, String courtId) {
        String id = new ObjectId().toHexString();
        mongoTemplate.insert(Booking.builder().id(id).bookingCode("IT-" + id)
                .customerId(customerId).facilityId(FACILITY_ID).courtId(courtId)
                .status(status).paymentStatus("COMPLETED".equals(status) ? "PAID" : "UNPAID")
                .createdAt(Instant.now().minusSeconds(86400)).build());
        return id;
    }

    private CreateCustomerReviewRequest request(String bookingId, int rating) {
        return new CreateCustomerReviewRequest(bookingId, rating, "San sach se", List.of());
    }

    private Review create(String token, String bookingId, int rating) {
        return reviewService.createReview(token, request(bookingId, rating));
    }

    private void assertError(HttpStatus status, String code, Runnable action) {
        AppException ex = assertThrows(AppException.class, action::run);
        assertEquals(status, ex.getStatus());
        assertEquals(code, ex.getErrorCode());
    }

    private void assertRating(double avg, int count) {
        Facility facility = mongoTemplate.findById(FACILITY_ID, Facility.class);
        assertNotNull(facility);
        assertEquals(avg, facility.getAvgRating(), 0.00001);
        assertEquals(count, facility.getReviewCount().intValue());
    }

    private long reviewCount() {
        return mongoTemplate.count(new Query(), Review.class);
    }

    // IT01: Tao danh gia hop le.
    @Test
    void it01_createValidReview() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        Review review = create(CUSTOMER_TOKEN, id, 5);
        assertNotNull(review.getId());
        assertEquals(id, review.getBookingId());
        assertEquals(CUSTOMER_ID, review.getCustomerId());
        assertEquals(FACILITY_ID, review.getFacilityId());
        assertEquals(COURT_ID, review.getCourtId());
        assertEquals(5, review.getRating().intValue());
        assertEquals("VISIBLE", review.getStatus());
        assertEquals(List.of(), review.getImages());
        assertEquals(1L, reviewCount());
        assertRating(5.0, 1);
    }

    // IT02: Khong danh gia don cua nguoi khac.
    @Test
    void it02_rejectOtherCustomerBooking() {
        String id = booking(OTHER_ID, "COMPLETED", COURT_ID);
        assertError(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", () -> create(CUSTOMER_TOKEN, id, 5));
        assertEquals(0L, reviewCount());
        assertRating(0.0, 0);
    }

    // IT03: Chi chap nhan booking COMPLETED.
    @Test
    void it03_rejectIncompleteBookings() {
        for (String status : List.of("PENDING_PAYMENT", "CONFIRMED", "EXPIRED", "CANCELLED")) {
            String id = booking(CUSTOMER_ID, status, COURT_ID);
            assertError(HttpStatus.CONFLICT, "BOOKING_NOT_COMPLETED", () -> create(CUSTOMER_TOKEN, id, 5));
        }
        assertEquals(0L, reviewCount());
        assertRating(0.0, 0);
    }

    // IT04: Moi booking chi danh gia mot lan.
    @Test
    void it04_rejectDuplicateReview() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        create(CUSTOMER_TOKEN, id, 5);
        assertError(HttpStatus.CONFLICT, "REVIEW_ALREADY_EXISTS", () -> create(CUSTOMER_TOKEN, id, 1));
        assertEquals(1L, reviewCount());
        assertRating(5.0, 1);
    }

    // IT05: Kiem tra diem danh gia 1..5.
    @Test
    void it05_rejectInvalidRating() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        for (int rating : new int[]{-1, 0, 6}) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_RATING", () -> create(CUSTOMER_TOKEN, id, rating));
        }
        assertError(HttpStatus.BAD_REQUEST, "INVALID_RATING", () -> reviewService.createReview(
                CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, null, "Noi dung", List.of())));
        assertEquals(0L, reviewCount());
    }

    // IT06: Kiem tra noi dung rong va qua dai.
    @Test
    void it06_rejectInvalidContent() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        for (String content : List.of("", "   ", "a".repeat(1001))) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_CONTENT", () -> reviewService.createReview(
                    CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, content, List.of())));
        }
        assertError(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_CONTENT", () -> reviewService.createReview(
                CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, null, List.of())));
        assertEquals(0L, reviewCount());
    }

    // IT07: Tu choi duong dan nguy hiem, file khong ton tai, anh trung va qua 5 anh.
    @Test
    void it07_rejectInvalidImages() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        String missing = "/uploads/1797000000000_abcdef_missing.png";
        for (String path : List.of("https://example.test/image.png", "/uploads/../secret.png",
                "/uploads/1797000000000_abcdef_bad.svg")) {
            assertError(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_IMAGE", () -> reviewService.createReview(
                    CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, "Noi dung", List.of(path))));
        }
        assertError(HttpStatus.BAD_REQUEST, "REVIEW_IMAGE_NOT_FOUND", () -> reviewService.createReview(
                CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, "Noi dung", List.of(missing))));
        assertError(HttpStatus.BAD_REQUEST, "DUPLICATE_IMAGES", () -> reviewService.createReview(
                CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, "Noi dung", List.of(missing, missing))));
        assertError(HttpStatus.BAD_REQUEST, "TOO_MANY_IMAGES", () -> reviewService.createReview(
                CUSTOMER_TOKEN, new CreateCustomerReviewRequest(id, 5, "Noi dung",
                        List.of("1", "2", "3", "4", "5", "6"))));
        assertEquals(0L, reviewCount());
    }

    // IT08: Anh hop le trong thu muc tam, khong ghi vao frontend/public/uploads.
    @Test
    void it08_saveValidImage() throws Exception {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        String name = "1797000000000_abcdef_test.png";
        Files.write(uploadDir.resolve(name), Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aZ1sAAAAASUVORK5CYII="));
        String path = "/uploads/" + name;
        Review review = reviewService.createReview(CUSTOMER_TOKEN,
                new CreateCustomerReviewRequest(id, 4, "Co anh", List.of(path)));
        assertEquals(List.of(path), review.getImages());
        assertEquals(List.of(path), mongoTemplate.findById(review.getId(), Review.class).getImages());
        assertRating(4.0, 1);
    }

    // IT09: Hai request dong thoi cho cung booking.
    @Test
    void it09_concurrentDuplicateReview() throws Exception {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Object> task = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
            try {
                return create(CUSTOMER_TOKEN, id, 5);
            } catch (AppException ex) {
                return ex;
            }
        };
        try {
            Future<Object> first = executor.submit(task);
            Future<Object> second = executor.submit(task);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Object> results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(1L, results.stream().filter(Review.class::isInstance).count());
            AppException rejected = (AppException) results.stream().filter(AppException.class::isInstance)
                    .findFirst().orElseThrow();
            assertEquals(HttpStatus.CONFLICT, rejected.getStatus());
            assertTrue(List.of("REVIEW_ALREADY_EXISTS", "REVIEW_TRANSACTION_CONFLICT").contains(rejected.getErrorCode()));
            assertEquals(1L, reviewCount());
            assertRating(5.0, 1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(25, TimeUnit.SECONDS));
        }
    }

    // IT10: Loi update facility phai rollback review.
    @Test
    void it10_rollbackWhenFacilityUpdateFails() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        // Validator chi trong database test: khong cho reviewCount > 0.
        mongoTemplate.executeCommand(new Document("collMod", "facilities")
                .append("validator", new Document("reviewCount", new Document("$lte", 0)))
                .append("validationLevel", "strict").append("validationAction", "error"));
        RuntimeException error = assertThrows(RuntimeException.class, () -> create(CUSTOMER_TOKEN, id, 5));
        boolean validationError = false;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof com.mongodb.MongoException mongoError && mongoError.getCode() == 121) {
                validationError = true;
                break;
            }
        }
        assertTrue(validationError, "Phai that bai do MongoDB document validation (121)");
        assertEquals(0L, reviewCount());
        assertRating(0.0, 0);
        // Bo validator trong database test va thu lai.
        mongoTemplate.executeCommand(new Document("collMod", "facilities").append("validator", new Document()));
        create(CUSTOMER_TOKEN, id, 5);
        assertRating(5.0, 1);
    }

    // IT11: Tinh diem trung binh, chi tinh VISIBLE va lam tron 1 chu so.
    @Test
    void it11_recalculateVisibleRatings() {
        Review hidden = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", COURT_ID), 1);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(hidden.getId())),
                new Update().set("status", "HIDDEN"), Review.class);
        create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", COURT_ID), 5);
        create(OTHER_TOKEN, booking(OTHER_ID, "COMPLETED", COURT_ID), 5);
        create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", OTHER_COURT_ID), 3);
        assertEquals(4L, reviewCount());
        assertRating(4.3, 3);
    }

    // IT12: Public API khong hien thi HIDDEN va bookingId.
    @Test
    void it12_publicOnlyVisibleReviews() {
        Review hidden = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", COURT_ID), 1);
        Review visible = create(OTHER_TOKEN, booking(OTHER_ID, "COMPLETED", COURT_ID), 5);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(hidden.getId())),
                new Update().set("status", "HIDDEN"), Review.class);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(visible.getId())),
                new Update().set("ownerReply", OwnerReply.builder().content("Cam on").repliedAt(Instant.now()).build()), Review.class);
        var result = queryService.getPublicReviews(FACILITY_ID, COURT_ID, 0, 10);
        assertEquals(1, result.getData().size());
        var view = result.getData().get(0);
        assertEquals(visible.getId(), view.id());
        assertNull(view.bookingId());
        assertEquals("Khach hang B", view.customerName());
        assertEquals("Co so kiem thu", view.facilityName());
        assertEquals("San A", view.courtName());
        assertEquals("Cam on", view.ownerReply().getContent());
        assertEquals(1L, ((PageMeta) result.getMeta()).getTotalElements());
    }

    // IT13: Chi xem danh gia cua chinh minh, ke ca HIDDEN.
    @Test
    void it13_myReviewsIsolatedByCustomer() {
        String ownId = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        Review own = create(CUSTOMER_TOKEN, ownId, 4);
        create(OTHER_TOKEN, booking(OTHER_ID, "COMPLETED", COURT_ID), 5);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(own.getId())),
                new Update().set("status", "HIDDEN"), Review.class);
        var result = queryService.getMyReviews(CUSTOMER_TOKEN, 0, 10);
        assertEquals(1, result.getData().size());
        assertEquals(ownId, result.getData().get(0).bookingId());
        assertEquals("HIDDEN", result.getData().get(0).status());
        var other = queryService.getMyReviews(OTHER_TOKEN, 0, 10);
        assertEquals(1, other.getData().size());
        assertNotEquals(ownId, other.getData().get(0).bookingId());
    }

    // IT14: Loc san, sap xep moi nhat va phan trang.
    @Test
    void it14_filterAndPaginateReviews() {
        Review first = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", COURT_ID), 3);
        Review second = create(CUSTOMER_TOKEN, booking(CUSTOMER_ID, "COMPLETED", COURT_ID), 5);
        create(OTHER_TOKEN, booking(OTHER_ID, "COMPLETED", OTHER_COURT_ID), 4);
        // Dat createdAt khac nhau de test khong phu thuoc do nhanh cua may.
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(first.getId())),
                new Update().set("createdAt", Instant.now().minusSeconds(60)), Review.class);
        var page0 = queryService.getPublicReviews(null, COURT_ID, 0, 1);
        var meta0 = (PageMeta) page0.getMeta();
        assertEquals(second.getId(), page0.getData().get(0).id());
        assertEquals(2L, meta0.getTotalElements());
        assertEquals(2, meta0.getTotalPages());
        assertTrue(meta0.isHasNext());
        var page1 = queryService.getPublicReviews(FACILITY_ID, COURT_ID, 1, 1);
        assertEquals(first.getId(), page1.getData().get(0).id());
        assertFalse(((PageMeta) page1.getMeta()).isHasNext());
        assertTrue(queryService.getPublicReviews(FACILITY_ID, COURT_ID, 2, 1).getData().isEmpty());
        assertEquals(3, queryService.getPublicReviews(FACILITY_ID, null, 0, 10).getData().size());
    }

    // IT15: Kiem tra tham so loc va phan trang.
    @Test
    void it15_rejectInvalidQuery() {
        assertError(HttpStatus.BAD_REQUEST, "REVIEW_FILTER_REQUIRED", () -> queryService.getPublicReviews(null, null, 0, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_FILTER", () -> queryService.getPublicReviews("abc", null, 0, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getPublicReviews(FACILITY_ID, null, -1, 10));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", () -> queryService.getMyReviews(CUSTOMER_TOKEN, 0, 101));
        assertError(HttpStatus.BAD_REQUEST, "INVALID_FACILITY_COURT", () -> queryService.getPublicReviews(new ObjectId().toHexString(), COURT_ID, 0, 10));
        assertError(HttpStatus.NOT_FOUND, "COURT_NOT_FOUND", () -> queryService.getPublicReviews(null, new ObjectId().toHexString(), 0, 10));
    }

    // IT16: Khong cho OWNER-only hoac chua dang nhap dung API ca nhan.
    @Test
    void it16_rejectUnauthorizedOrOwnerOnly() {
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        assertError(HttpStatus.FORBIDDEN, "FORBIDDEN_CUSTOMER_ONLY", () -> create(OWNER_TOKEN, id, 5));
        assertError(HttpStatus.FORBIDDEN, "FORBIDDEN_CUSTOMER_ONLY", () -> queryService.getMyReviews(OWNER_TOKEN, 0, 10));
        assertError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", () -> create(null, id, 5));
        assertError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", () -> queryService.getMyReviews(null, 0, 10));
        assertEquals(0L, reviewCount());
    }

    // IT17: Tu choi tao review neu thieu unique index.
    @Test
    void it17_rejectMissingUniqueIndex() {
        mongoTemplate.getCollection("reviews").dropIndex("bookingId_1");
        String id = booking(CUSTOMER_ID, "COMPLETED", COURT_ID);
        assertError(HttpStatus.SERVICE_UNAVAILABLE, "REVIEW_INDEX_NOT_AVAILABLE", () -> create(CUSTOMER_TOKEN, id, 5));
        assertEquals(0L, reviewCount());
        assertRating(0.0, 0);
    }
}
