
package com.example.backend.services;

import com.example.backend.models.Booking;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "sportbooking.booking.expiration.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class BookingExpirationScheduler {

    private final MongoTemplate mongoTemplate;

    private final BookingExpirationService
            bookingExpirationService;

    // So booking toi da trong moi lan quet
    private static final int BATCH_SIZE = 100;

    // Luu vi tri quet de tranh bo sot booking
    private String lastBookingId;

    // Tu dong chay sau moi 60 giay
    @Scheduled(
            fixedDelayString =
                "${sportbooking.booking.expiration.fixed-delay-ms:60000}",
            initialDelayString =
                "${sportbooking.booking.expiration.initial-delay-ms:60000}"
    )
    public void processExpiredBookings() {

        Instant now = Instant.now();

        // Tim booking chua thanh toan va da het han
        Criteria criteria = Criteria
                .where("status")
                .is("PENDING_PAYMENT")
                .and("paymentStatus")
                .in("UNPAID", "PAYMENT_FAILED")
                .and("holdExpiresAt")
                .ne(null)
                .lte(now);

        // Tiep tuc quet tu vi tri truoc do
        if (lastBookingId != null) {
            criteria.and("_id").gt(lastBookingId);
        }

        Query query = Query.query(criteria)
                .with(Sort.by(
                        Sort.Direction.ASC,
                        "_id"
                ))
                .limit(BATCH_SIZE);

        query.fields().include("_id");

        List<Booking> bookings = mongoTemplate.find(
                query,
                Booking.class
        );

        if (bookings.isEmpty()) {
            lastBookingId = null;
            return;
        }

        int expiredCount = 0;
        int skippedCount = 0;
        int failedCount = 0;

        // Xu ly rieng tung booking
        for (Booking booking : bookings) {

            lastBookingId = booking.getId();

            try {
                boolean expired =
                        bookingExpirationService.expireBooking(
                                booking.getId(),
                                now
                        );

                if (expired) {
                    expiredCount++;

                    log.info(
                            "Booking expired: {}",
                            booking.getId()
                    );

                } else {
                    skippedCount++;
                }

            } catch (RuntimeException ex) {

                failedCount++;

                log.warn(
                        "Cannot expire booking: {}",
                        booking.getId(),
                        ex
                );
            }
        }

        // Quet lai tu dau khi da het danh sach
        if (bookings.size() < BATCH_SIZE) {
            lastBookingId = null;
        }

        log.info(
                "Expiration finished: scanned={}, expired={}, skipped={}, failed={}",
                bookings.size(),
                expiredCount,
                skippedCount,
                failedCount
        );
    }
}
