
package com.example.backend.services;

import com.example.backend.dtos.booking.CreateCustomerBookingRequest;
import com.example.backend.dtos.booking.CreateCustomerBookingRequest.BookingItemRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.Court;
import com.example.backend.models.User;
import com.example.backend.repositories.CourtRepository;
import com.example.backend.security.AuthHelper;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilitySlotView;
import com.example.backend.services.PublicCourtAvailabilityService.AvailabilityView;
import com.example.backend.services.CustomerBookingReservationService.CreationResult;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.IndexOptions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(
        named = "RUN_BOOKING_INTEGRATION_TESTS",
        matches = "true"
)
class CustomerBookingReservationIntegrationTest {

    private MongoClient mongoClient;
    private MongoTemplate mongoTemplate;
    private String databaseName;

    private CustomerBookingReservationService service;

    private static final String TOKEN = "Bearer integration-test";

    private static final String CUSTOMER_ID =
            "690100000000000000000001";

    private static final String COURT_ID =
            "690100000000000000000002";

    private static final String FACILITY_ID =
            "690100000000000000000003";

    private static final ZoneId ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");

    private LocalDate date;

    @BeforeEach
    void setUp() {

        // Moi test su dung mot Database rieng
        databaseName = "sportbooking_it_"
                + UUID.randomUUID()
                .toString()
                .replace("-", "");

        mongoClient = MongoClients.create(
                "mongodb://localhost:27017/"
                + "?replicaSet=rs0"
                + "&serverSelectionTimeoutMS=5000"
        );

        var factory =
                new SimpleMongoClientDatabaseFactory(
                        mongoClient,
                        databaseName
                );

        mongoTemplate = new MongoTemplate(factory);

        // Tao collection rieng cho kiem thu
        mongoTemplate.createCollection(Booking.class);
        mongoTemplate.createCollection(BookingSlot.class);

        // Tao unique partial index chong dat trung
        mongoTemplate.getCollection("booking_slots")
                .createIndex(
                        Indexes.ascending(
                                "courtId",
                                "slotDate",
                                "startAt"
                        ),
                        new IndexOptions()
                                .unique(true)
                                .partialFilterExpression(
                                        Filters.in(
                                                "status",
                                                "HOLD",
                                                "BOOKED"
                                        )
                                )
                );

        date = LocalDate.now(ZONE).plusDays(3);

        // Gia lap xac thuc tai khoan
        AuthHelper authHelper = mock(AuthHelper.class);

        User customer = User.builder()
                .id(CUSTOMER_ID)
                .status("ACTIVE")
                .roles(List.of("CUSTOMER"))
                .build();

        when(authHelper.authenticateCustomer(TOKEN))
                .thenReturn(customer);

        // Gia lap thong tin san
        CourtRepository courtRepository =
                mock(CourtRepository.class);

        Court court = Court.builder()
                .id(COURT_ID)
                .facilityId(FACILITY_ID)
                .name("San kiem thu")
                .status("AVAILABLE")
                .build();

        when(courtRepository.findById(COURT_ID))
                .thenReturn(Optional.of(court));

        // Co tinh tra ve AVAILABLE de kiem tra
        // lop bao ve transaction va unique index
        PublicCourtAvailabilityService availabilityService =
                mock(PublicCourtAvailabilityService.class);

        when(availabilityService.getAvailability(
                COURT_ID,
                date.toString()
        )).thenReturn(
                new AvailabilityView(
                        COURT_ID,
                        date.toString(),
                        ZONE.getId(),
                        List.of(
                                slot("08:00", "09:00", 150000),
                                slot("09:00", "10:00", 200000)
                        )
                )
        );

        CustomerBookingService bookingService =
                new CustomerBookingService(
                        authHelper,
                        courtRepository,
                        availabilityService
                );

        // Su dung service va transaction that
        service = new CustomerBookingReservationService(
                authHelper,
                bookingService,
                factory,
                mongoTemplate
        );
    }

    // Chi xoa Database kiem thu do test vua tao
    @AfterEach
    void tearDown() {

        if (mongoClient != null) {
            try {
                if (databaseName != null
                        && databaseName.matches(
                                "sportbooking_it_[0-9a-f]{32}"
                        )) {

                    mongoClient
                            .getDatabase(databaseName)
                            .drop();
                }
            } finally {
                mongoClient.close();
            }
        }
    }

    private String dateTime(String time) {
        return date + "T" + time + ":00+07:00";
    }

    private BookingItemRequest item(
            String start,
            String end
    ) {
        return new BookingItemRequest(
                date.toString(),
                dateTime(start),
                dateTime(end)
        );
    }

    private AvailabilitySlotView slot(
            String start,
            String end,
            long price
    ) {
        return new AvailabilitySlotView(
                date + "_" + start,
                start,
                end,
                dateTime(start),
                dateTime(end),
                start + " - " + end,
                BigDecimal.valueOf(price),
                "VND",
                "AVAILABLE",
                "AVAILABLE",
                null
        );
    }

    private CreateCustomerBookingRequest request(
            BookingItemRequest... items
    ) {
        return new CreateCustomerBookingRequest(
                COURT_ID,
                List.of(items),
                null,
                "Integration test"
        );
    }

    private long bookingCount() {
        return mongoTemplate.count(
                new Query(),
                Booking.class
        );
    }

    private long slotCount() {
        return mongoTemplate.count(
                new Query(),
                BookingSlot.class
        );
    }

    // IT01: Tao booking nhieu slot va gui lai request
    @Test
    void testCreateBookingAndReplay() {

        var request = request(
                item("08:00", "09:00"),
                item("09:00", "10:00")
        );

        var first = service.createBooking(
                TOKEN,
                "integration-001",
                request
        );

        assertFalse(first.replayed());

        assertEquals(
                "PENDING_PAYMENT",
                first.booking().status()
        );

        assertEquals(
                "UNPAID",
                first.booking().paymentStatus()
        );

        assertEquals(1L, bookingCount());
        assertEquals(2L, slotCount());

        var savedBooking = mongoTemplate.findById(
                first.booking().bookingId(),
                Booking.class
        );

        assertNotNull(savedBooking);

        assertEquals(
                0,
                savedBooking.getPriceDetails()
                        .getOriginalAmount()
                        .compareTo(BigDecimal.valueOf(350000))
        );

        assertEquals(
                0,
                savedBooking.getPriceDetails()
                        .getDepositRequired()
                        .compareTo(BigDecimal.valueOf(70000))
        );

        assertEquals(
                savedBooking.getCreatedAt().plusSeconds(3600),
                savedBooking.getHoldExpiresAt()
        );

        for (BookingSlot slot :
                mongoTemplate.findAll(BookingSlot.class)) {

            assertEquals("HOLD", slot.getStatus());

            assertEquals(
                    savedBooking.getId(),
                    slot.getBookingId()
            );

            assertEquals(
                    savedBooking.getHoldExpiresAt(),
                    slot.getExpiresAt()
            );
        }

        // Gui lai cung key
        var replay = service.createBooking(
                TOKEN,
                "integration-001",
                request
        );

        assertTrue(replay.replayed());

        assertEquals(
                first.booking().bookingId(),
                replay.booking().bookingId()
        );

        assertEquals(1L, bookingCount());
        assertEquals(2L, slotCount());

        // Doc lai booking tu Database that
        var detail = service.getMyBooking(
                TOKEN,
                first.booking().bookingId()
        );

        assertEquals(
                first.booking().bookingId(),
                detail.bookingId()
        );
    }

    // IT02: Rollback neu mot trong hai slot bi trung
    @Test
    void testRollbackWhenOneSlotConflicts() {

        // Booking dau tien chiem slot thu hai
        var existing = service.createBooking(
                TOKEN,
                "rollback-existing",
                request(item("09:00", "10:00"))
        );

        // Booking moi muon chiem ca hai slot
        AppException ex = assertThrows(
                AppException.class,
                () -> service.createBooking(
                        TOKEN,
                        "rollback-new",
                        request(
                                item("08:00", "09:00"),
                                item("09:00", "10:00")
                        )
                )
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SLOT_UNAVAILABLE", ex.getErrorCode());

        // Khong duoc luu booking hoac slot do dang
        assertEquals(1L, bookingCount());
        assertEquals(1L, slotCount());

        BookingSlot remaining = mongoTemplate
                .findAll(BookingSlot.class)
                .get(0);

        assertEquals(
                existing.booking().bookingId(),
                remaining.getBookingId()
        );

        // Slot dau tien van co the dat
        var available = service.createBooking(
                TOKEN,
                "rollback-first-slot",
                request(item("08:00", "09:00"))
        );

        assertNotNull(available.booking().bookingId());
        assertEquals(2L, bookingCount());
        assertEquals(2L, slotCount());
    }

    // Ket qua cua mot request dong thoi
    private record Outcome(
            String key,
            CreationResult result,
            AppException error
    ) {}

    private Outcome reserveConcurrently(
            CountDownLatch start,
            String key,
            CreateCustomerBookingRequest request
    ) throws InterruptedException {

        start.await();

        try {
            return new Outcome(
                    key,
                    service.createBooking(TOKEN, key, request),
                    null
            );
        } catch (AppException ex) {
            return new Outcome(key, null, ex);
        }
    }

    // IT03: Hai request dat cung slot dong thoi
    @Test
    void testConcurrentBooking() throws Exception {

        var request = request(item("08:00", "09:00"));

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<Outcome> futureA = executor.submit(
                    () -> reserveConcurrently(
                            start,
                            "concurrent-a",
                            request
                    )
            );

            Future<Outcome> futureB = executor.submit(
                    () -> reserveConcurrently(
                            start,
                            "concurrent-b",
                            request
                    )
            );

            // Cho ca hai request bat dau
            start.countDown();

            Outcome a = futureA.get(30, TimeUnit.SECONDS);
            Outcome b = futureB.get(30, TimeUnit.SECONDS);

            long successCount = List.of(a, b)
                    .stream()
                    .filter(outcome -> outcome.result() != null)
                    .count();

            // Chi mot request duoc chiem slot
            assertEquals(1L, successCount);
            assertEquals(1L, bookingCount());
            assertEquals(1L, slotCount());

            Outcome failed =
                    a.error() != null ? a : b;

            assertNotNull(failed.error());

            assertTrue(
                    List.of(
                            "SLOT_UNAVAILABLE",
                            "BOOKING_TRANSACTION_UNAVAILABLE"
                    ).contains(
                            failed.error().getErrorCode()
                    )
            );

            // Thu lai sau khi request thang da commit
            AppException retryError = assertThrows(
                    AppException.class,
                    () -> service.createBooking(
                            TOKEN,
                            failed.key(),
                            request
                    )
            );

            assertEquals(
                    HttpStatus.CONFLICT,
                    retryError.getStatus()
            );

            assertEquals(
                    "SLOT_UNAVAILABLE",
                    retryError.getErrorCode()
            );

            assertEquals(1L, bookingCount());
            assertEquals(1L, slotCount());

        } finally {
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    // IT04: Dat lai slot HOLD da het han
    @Test
    void testExpiredHoldCanBeRebooked() {

        var request = request(item("08:00", "09:00"));

        var oldBooking = service.createBooking(
                TOKEN,
                "expired-old",
                request
        );

        String oldId = oldBooking.booking().bookingId();

        Instant expiredAt = Instant.now().minusSeconds(60);

        // Gia lap het han trong Database kiem thu rieng
        mongoTemplate.updateMulti(
                Query.query(
                        Criteria.where("bookingId").is(oldId)
                ),
                new Update()
                        .set("expiresAt", expiredAt),
                BookingSlot.class
        );

        mongoTemplate.updateFirst(
                Query.query(
                        Criteria.where("id").is(oldId)
                ),
                new Update()
                        .set("holdExpiresAt", expiredAt),
                Booking.class
        );

        var newBooking = service.createBooking(
                TOKEN,
                "expired-new",
                request
        );

        assertNotEquals(
                oldId,
                newBooking.booking().bookingId()
        );

        List<BookingSlot> slots =
                mongoTemplate.findAll(BookingSlot.class);

        long releasedCount = slots.stream()
                .filter(s -> "RELEASED".equals(s.getStatus()))
                .count();

        long holdingCount = slots.stream()
                .filter(s -> "HOLD".equals(s.getStatus()))
                .count();

        assertEquals(1L, releasedCount);
        assertEquals(1L, holdingCount);

        assertEquals(2L, bookingCount());
        assertEquals(2L, slotCount());

        BookingSlot activeSlot = slots.stream()
                .filter(s -> "HOLD".equals(s.getStatus()))
                .findFirst()
                .orElseThrow();

        assertEquals(
                newBooking.booking().bookingId(),
                activeSlot.getBookingId()
        );
    }

// Tao du lieu lich su trong database kiem thu
private Booking historyBooking(
        String code,
        String customerId,
        String status,
        Instant createdAt
) {
    return Booking.builder()
            .id(new org.bson.types.ObjectId().toHexString())
            .bookingCode(code)
            .customerId(customerId)
            .courtId(COURT_ID)
            .facilityId(FACILITY_ID)
            .items(List.of())
            .status(status)
            .paymentStatus(
                    "CONFIRMED".equals(status)
                            ? "DEPOSIT_PAID" : "UNPAID"
            )
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build();
}

// Kiem tra khong the xem don cua khach hang khac
@Test
void testBookingHistoryOwnership() {
    Instant now = Instant.now();

    mongoTemplate.insert(historyBooking(
            "SB-MY-001",
            CUSTOMER_ID,
            "CONFIRMED",
            now
    ));

    mongoTemplate.insert(historyBooking(
            "SB-OTHER-001",
            "690100000000000000000099",
            "CONFIRMED",
            now
    ));

    var result = service.getMyBookings(
            TOKEN, null, null, 0, 10, "createdAt,desc"
    );

    assertEquals(2L, bookingCount());
    assertEquals(1, result.data().size());
    assertEquals("SB-MY-001", result.data().get(0).bookingCode());
    assertEquals(1L, result.meta().get("totalElements"));

    // Khong the tim don cua nguoi khac bang keyword
    var other = service.getMyBookings(
            TOKEN, null, "SB-OTHER", 0, 10, "createdAt,desc"
    );

    assertTrue(other.data().isEmpty());
}

// Kiem tra tim kiem, loc va phan trang tren MongoDB
@Test
void testBookingHistoryFiltersAndPagination() {
    Instant now = Instant.now();

    mongoTemplate.insert(historyBooking(
            "SB-TEST-001",
            CUSTOMER_ID,
            "CONFIRMED",
            now.minusSeconds(120)
    ));

    mongoTemplate.insert(historyBooking(
            "SB-TEST-002",
            CUSTOMER_ID,
            "PENDING_PAYMENT",
            now.minusSeconds(60)
    ));

    mongoTemplate.insert(historyBooking(
            "SB-TEST-003",
            CUSTOMER_ID,
            "CANCELLED",
            now
    ));

    // Loc theo trang thai
    var confirmed = service.getMyBookings(
            TOKEN, "CONFIRMED", null, 0, 10, "createdAt,desc"
    );

    assertEquals(1, confirmed.data().size());
    assertEquals("CONFIRMED", confirmed.data().get(0).status());

    // Tim kiem khong phan biet hoa thuong
    var search = service.getMyBookings(
            TOKEN, null, "sb-test-002", 0, 10, "createdAt,desc"
    );

    assertEquals(1, search.data().size());
    assertEquals("SB-TEST-002", search.data().get(0).bookingCode());

    // Khong dien giai keyword nhu bieu thuc regex
    var literal = service.getMyBookings(
            TOKEN, null, ".*", 0, 10, "createdAt,desc"
    );

    assertTrue(literal.data().isEmpty());

    // Kiem tra trang thai HOLD tuong thich
    var pending = service.getMyBookings(
            TOKEN, "HOLD", null, 0, 10, "createdAt,desc"
    );

    assertEquals(1, pending.data().size());
    assertEquals("PENDING_PAYMENT", pending.data().get(0).status());

    // Kiem tra trang dau tien
    var first = service.getMyBookings(
            TOKEN, null, null, 0, 1, "createdAt,desc"
    );

    assertEquals(1, first.data().size());
    assertEquals(3L, first.meta().get("totalElements"));
    assertEquals(3L, first.meta().get("totalPages"));
    assertEquals(true, first.meta().get("hasNext"));
    assertEquals("SB-TEST-003", first.data().get(0).bookingCode());

    // Kiem tra trang tiep theo
    var second = service.getMyBookings(
            TOKEN, null, null, 1, 1, "createdAt,desc"
    );

    assertEquals("SB-TEST-002", second.data().get(0).bookingCode());

    // Kiem tra sap xep tang dan
    var ascending = service.getMyBookings(
            TOKEN, null, null, 0, 1, "createdAt,asc"
    );

    assertEquals("SB-TEST-001", ascending.data().get(0).bookingCode());
}

}
