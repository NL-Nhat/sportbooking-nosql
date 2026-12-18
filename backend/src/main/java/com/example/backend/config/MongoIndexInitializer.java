package com.example.backend.config;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tự động đảm bảo các Unique / Partial Unique Index bắt buộc cho nghiệp vụ đặt sân,
 * thanh toán và đánh giá luôn tồn tại trên MongoDB khi khởi động Backend.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MongoIndexInitializer implements ApplicationRunner {

    private final MongoTemplate mongoTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureBookingSlotPartialUniqueIndex();
            ensurePaymentPartialUniqueIndexes();
            ensureReviewUniqueIndex();
        } catch (Exception ex) {
            log.warn("Không thể tự động kiểm tra/khởi tạo index MongoDB khi khởi động: {}", ex.getMessage());
        }
    }

    private void ensureBookingSlotPartialUniqueIndex() {
        MongoCollection<Document> collection = mongoTemplate.getCollection("booking_slots");
        Document expectedKey = new Document("courtId", 1)
                .append("slotDate", 1)
                .append("startAt", 1);

        for (Document index : collection.listIndexes()) {
            if (!Boolean.TRUE.equals(index.get("unique"))) {
                continue;
            }
            if (!expectedKey.equals(index.get("key"))) {
                continue;
            }
            Document partialFilter = index.get("partialFilterExpression", Document.class);
            if (partialFilter == null || partialFilter.size() != 1) {
                continue;
            }
            Document statusFilter = partialFilter.get("status", Document.class);
            if (statusFilter == null || statusFilter.size() != 1) {
                continue;
            }
            Object values = statusFilter.get("$in");
            if (values instanceof List<?> statuses
                    && new HashSet<>(statuses).equals(Set.of("HOLD", "BOOKED"))) {
                return;
            }
        }

        Document partialFilter = new Document(
                "status",
                new Document("$in", List.of("HOLD", "BOOKED"))
        );
        collection.createIndex(
                expectedKey,
                new IndexOptions()
                        .name("uniq_active_court_slot")
                        .unique(true)
                        .partialFilterExpression(partialFilter)
        );
        log.info("Đã khởi tạo Partial Unique Index uniq_active_court_slot cho collection booking_slots.");
    }

    private void ensurePaymentPartialUniqueIndexes() {
        MongoCollection<Document> collection = mongoTemplate.getCollection("payments");
        boolean hasTxnIndex = false;
        boolean hasEventIndex = false;

        for (Document index : collection.listIndexes()) {
            if (!Boolean.TRUE.equals(index.get("unique"))) {
                continue;
            }
            Document key = index.get("key", Document.class);
            Document partialFilter = index.get("partialFilterExpression", Document.class);
            if (key == null || partialFilter == null) {
                continue;
            }
            if (new Document("transactionCode", 1).equals(key)
                    && hasStringTypeFilter(partialFilter, "transactionCode")) {
                hasTxnIndex = true;
            }
            if (new Document("providerEventId", 1).equals(key)
                    && hasStringTypeFilter(partialFilter, "providerEventId")) {
                hasEventIndex = true;
            }
        }

        if (!hasTxnIndex) {
            collection.createIndex(
                    new Document("transactionCode", 1),
                    new IndexOptions()
                            .name("uniq_payment_transaction_code")
                            .unique(true)
                            .partialFilterExpression(
                                    new Document("transactionCode", new Document("$type", "string"))
                            )
            );
            log.info("Đã khởi tạo Partial Unique Index uniq_payment_transaction_code cho collection payments.");
        }

        if (!hasEventIndex) {
            collection.createIndex(
                    new Document("providerEventId", 1),
                    new IndexOptions()
                            .name("uniq_payment_provider_event_id")
                            .unique(true)
                            .partialFilterExpression(
                                    new Document("providerEventId", new Document("$type", "string"))
                            )
            );
            log.info("Đã khởi tạo Partial Unique Index uniq_payment_provider_event_id cho collection payments.");
        }
    }

    private void ensureReviewUniqueIndex() {
        MongoCollection<Document> collection = mongoTemplate.getCollection("reviews");
        Document expectedKey = new Document("bookingId", 1);

        for (Document index : collection.listIndexes()) {
            if (Boolean.TRUE.equals(index.get("unique"))
                    && expectedKey.equals(index.get("key"))) {
                return;
            }
        }

        collection.createIndex(
                expectedKey,
                new IndexOptions()
                        .name("uniq_review_booking_id")
                        .unique(true)
        );
        log.info("Đã khởi tạo Unique Index uniq_review_booking_id cho collection reviews.");
    }

    private boolean hasStringTypeFilter(Document partialFilter, String field) {
        if (partialFilter.size() != 1) {
            return false;
        }
        Document condition = partialFilter.get(field, Document.class);
        return condition != null
                && condition.size() == 1
                && "string".equals(condition.get("$type"));
    }
}
