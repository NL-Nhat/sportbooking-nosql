
package com.example.backend.services;

import com.example.backend.models.Booking;
import com.example.backend.models.BookingSlot;
import com.example.backend.models.embedded.PriceDetails;

import com.mongodb.client.result.UpdateResult;

import lombok.RequiredArgsConstructor;

import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookingExpirationService {

    private final MongoTemplate mongoTemplate;

    private final MongoDatabaseFactory mongoDatabaseFactory;

    // Xu ly mot booking het han (dung MongoDB Transaction neu Replica Set/Atlas, hoac truc tiep neu Standalone)
    public boolean expireBooking(
            String bookingId,
            Instant now
    ) {
        org.bson.Document hello = mongoTemplate.executeCommand(new org.bson.Document("hello", 1));
        boolean supportsTransactions = hello != null
                && (hello.getString("setName") != null || "isdbgrid".equals(hello.getString("msg")));

        if (!supportsTransactions) {
            return expireBookingInternal(bookingId, now);
        }

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(
                        new MongoTransactionManager(
                                mongoDatabaseFactory
                        )
                );

        return Boolean.TRUE.equals(
                transactionTemplate.execute(status ->
                        expireBookingInternal(bookingId, now)
                )
        );
    }

    private boolean expireBookingInternal(
            String bookingId,
            Instant now
    ) {

        Booking booking = mongoTemplate.findById(
                bookingId,
                Booking.class
        );

        // Chi xu ly booking dang cho thanh toan
        if (booking == null
                || !"PENDING_PAYMENT".equals(
                        booking.getStatus()
                )) {
            return false;
        }

        // Kiem tra han giu cho
        if (booking.getHoldExpiresAt() == null
                || booking.getHoldExpiresAt().isAfter(now)) {
            return false;
        }

        // Khong huy booking da thanh toan
        if (booking.getPaymentStatus() == null
                || !Set.of("UNPAID", "PAYMENT_FAILED")
                        .contains(booking.getPaymentStatus())) {
            return false;
        }

        PriceDetails price = booking.getPriceDetails();

        if (price == null
                || price.getPaidAmount() == null
                || price.getPaidAmount().signum() != 0) {
            return false;
        }

        // Khong xu ly neu booking co slot da BOOKED
        boolean hasBookedSlot = mongoTemplate.exists(
                Query.query(
                        Criteria.where("bookingId")
                                .is(bookingId)
                                .and("status")
                                .is("BOOKED")
                ),
                BookingSlot.class
        );

        if (hasBookedSlot) {
            return false;
        }

        // Cap nhat booking co dieu kien
        Query bookingQuery = Query.query(
                Criteria.where("_id")
                        .is(bookingId)
                        .and("status")
                        .is("PENDING_PAYMENT")
                        .and("paymentStatus")
                        .is(booking.getPaymentStatus())
                        .and("holdExpiresAt")
                        .ne(null)
                        .lte(now)
        );

        Update bookingUpdate = new Update()
                .set("status", "EXPIRED")
                .set("updatedAt", now);

        UpdateResult result = mongoTemplate.updateFirst(
                bookingQuery,
                bookingUpdate,
                Booking.class
        );

        // Trang thai da thay doi, dung xu ly
        if (result.getModifiedCount() != 1) {
            return false;
        }

        // Giai phong cac slot HOLD cua booking
        Query slotQuery = Query.query(
                Criteria.where("bookingId")
                        .is(bookingId)
                        .and("status")
                        .is("HOLD")
        );

        Update slotUpdate = new Update()
                .set("status", "RELEASED")
                .set("expiresAt", null)
                .set("updatedAt", now);

        mongoTemplate.updateMulti(
                slotQuery,
                slotUpdate,
                BookingSlot.class
        );

        return true;
    }
}
