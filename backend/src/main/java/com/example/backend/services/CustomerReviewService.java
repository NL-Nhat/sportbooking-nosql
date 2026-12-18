
package com.example.backend.services;

import com.example.backend.dtos.review.CreateCustomerReviewRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.security.AuthHelper;

import com.mongodb.MongoException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.util.HashSet;
import lombok.RequiredArgsConstructor;

import org.bson.Document;
import org.bson.types.ObjectId;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CustomerReviewService {

    private final AuthHelper authHelper;

    private final MongoTemplate mongoTemplate;

    private final MongoDatabaseFactory mongoDatabaseFactory;
    private final FileUploadService fileUploadService;

    // Tao danh gia cua khach hang
    public Review createReview(
            String authorizationHeader,
            CreateCustomerReviewRequest request
    ) {

        User customer = authHelper.authenticateCustomer(
                authorizationHeader
        );

        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Chỉ khách hàng được gửi đánh giá"
            );
        }

        validateRequest(request);

        String bookingId =
                new ObjectId(request.bookingId())
                        .toHexString();

        verifyReviewIndex();

        org.bson.Document hello = mongoTemplate.executeCommand(new org.bson.Document("hello", 1));
        boolean supportsTransactions = hello != null
                && (hello.getString("setName") != null || "isdbgrid".equals(hello.getString("msg")));

        try {
            if (!supportsTransactions) {
                return createReviewInternal(
                        customer.getId(),
                        bookingId,
                        request
                );
            }

            TransactionTemplate transactionTemplate =
                    new TransactionTemplate(
                            new MongoTransactionManager(
                                    mongoDatabaseFactory
                            )
                    );

            return transactionTemplate.execute(status ->
                    createReviewInternal(
                            customer.getId(),
                            bookingId,
                            request
                    )
            );

        } catch (DuplicateKeyException ex) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "REVIEW_ALREADY_EXISTS",
                    "Đơn đặt sân đã được đánh giá"
            );

        } catch (RuntimeException ex) {

            Throwable cause = ex;

            while (cause != null) {

                if (cause instanceof MongoException mongoError) {

                    if (mongoError.hasErrorLabel(
                            "UnknownTransactionCommitResult"
                    )) {
                        throw new AppException(
                                HttpStatus.SERVICE_UNAVAILABLE,
                                "REVIEW_RESULT_UNKNOWN",
                                "Chưa xác định kết quả đánh giá. Vui lòng kiểm tra lại"
                        );
                    }

                    if (mongoError.hasErrorLabel(
                            "TransientTransactionError"
                    )) {
                        throw new AppException(
                                HttpStatus.CONFLICT,
                                "REVIEW_TRANSACTION_CONFLICT",
                                "Dữ liệu đang được cập nhật. Vui lòng thử lại"
                        );
                    }
                }

                cause = cause.getCause();
            }

            throw ex;
        }
    }

    // Kiem tra du lieu nguoi dung nhap
    private void validateRequest(
            CreateCustomerReviewRequest request
    ) {

        if (request == null
                || request.bookingId() == null
                || !ObjectId.isValid(request.bookingId())) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_BOOKING_ID",
                    "Mã đơn đặt sân không hợp lệ"
            );
        }

        if (request.rating() == null
                || request.rating() < 1
                || request.rating() > 5) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_RATING",
                    "Điểm đánh giá phải từ 1 đến 5 sao"
            );
        }

        if (request.content() == null
                || request.content().isBlank()
                || request.content().trim().length() > 1000) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REVIEW_CONTENT",
                    "Nội dung đánh giá phải từ 1 đến 1000 ký tự"
            );
        }

            validateImages(request.images());
    }

// Kiem tra anh dinh kem
private void validateImages(List<String> images) {

    // Khong bat buoc dinh kem anh
    if (images == null || images.isEmpty()) {
        return;
    }

    // Toi da 5 anh cho mot danh gia
    if (images.size() > 5) {
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "TOO_MANY_IMAGES",
                "Chỉ được đính kèm tối đa 5 ảnh"
        );
    }

    // Khong cho phep anh trung lap
    if (new HashSet<>(images).size() != images.size()) {
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "DUPLICATE_IMAGES",
                "Danh sách ảnh không được trùng lặp"
        );
    }

    Path uploadDir = fileUploadService
            .resolveFrontendPublicUploadsDir()
            .toAbsolutePath()
            .normalize();

    for (String image : images) {

        // Chi chap nhan duong dan do API upload tao ra
        if (image == null
                || image.length() > 255
                || !image.matches(
                    "^/uploads/[0-9]{13}_[a-f0-9]{6}_[a-z0-9._-]+\\.(jpg|jpeg|png|webp|gif)$"
                )) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REVIEW_IMAGE",
                    "Đường dẫn ảnh đánh giá không hợp lệ"
            );
        }

        String fileName = image.substring(
                "/uploads/".length()
        );

        Path imagePath = uploadDir
                .resolve(fileName)
                .normalize();

        // Kiem tra file ton tai trong thu muc uploads
        if (!imagePath.startsWith(uploadDir)
                || !Files.isRegularFile(
                        imagePath,
                        LinkOption.NOFOLLOW_LINKS
                )) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "REVIEW_IMAGE_NOT_FOUND",
                    "Không tìm thấy ảnh đã tải lên"
            );
        }
    }
}

    // Xu ly tao danh gia trong transaction
    private Review createReviewInternal(
            String customerId,
            String bookingId,
            CreateCustomerReviewRequest request
    ) {

        Booking booking = mongoTemplate.findById(
                bookingId,
                Booking.class
        );

        // Kiem tra quyen so huu don dat san
        if (booking == null
                || !Objects.equals(
                        booking.getCustomerId(),
                        customerId
                )) {

            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        // Chi danh gia don da hoan thanh
        if (!"COMPLETED".equals(booking.getStatus())) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "BOOKING_NOT_COMPLETED",
                    "Chỉ được đánh giá sau khi hoàn thành buổi chơi"
            );
        }

        // Kiem tra booking da duoc danh gia hay chua
        boolean alreadyReviewed = mongoTemplate.exists(
                Query.query(
                        Criteria.where("bookingId")
                                .is(bookingId)
                ),
                Review.class
        );

        if (alreadyReviewed) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "REVIEW_ALREADY_EXISTS",
                    "Đơn đặt sân đã được đánh giá"
            );
        }

        Facility facility = mongoTemplate.findById(
                booking.getFacilityId(),
                Facility.class
        );

        if (facility == null) {

            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "FACILITY_NOT_FOUND",
                    "Không tìm thấy cơ sở thể thao"
            );
        }

        Instant now = Instant.now();

        // Tao danh gia
        Review review = Review.builder()
                .bookingId(bookingId)
                .customerId(customerId)
                .facilityId(booking.getFacilityId())
                .courtId(booking.getCourtId())
                .rating(request.rating())
                .content(request.content().trim())
                .images(
                        request.images() == null
                                ? List.of()
                                : List.copyOf(request.images())
                )
                .status("VISIBLE")
                .createdAt(now)
                .updatedAt(now)
                .build();

        Review savedReview = mongoTemplate.insert(review);

        // Cap nhat diem danh gia cua co so
        recalculateFacilityRating(
                booking.getFacilityId()
        );

        return savedReview;
    }

    // Tinh lai diem trung binh va tong so danh gia
    private void recalculateFacilityRating(
            String facilityId
    ) {

        Query query = Query.query(
                Criteria.where("facilityId")
                        .is(facilityId)
                        .and("status")
                        .is("VISIBLE")
        );

        query.fields().include("rating");

        List<Review> reviews = mongoTemplate.find(
                query,
                Review.class
        );

        int count = reviews.size();

        double average = reviews.stream()
                .filter(review -> review.getRating() != null)
                .mapToInt(Review::getRating)
                .average()
                .orElse(0.0);

        // Lam tron 1 chu so thap phan
        average = Math.round(average * 10.0) / 10.0;

        var result = mongoTemplate.updateFirst(
                Query.query(
                        Criteria.where("_id").is(facilityId)
                ),
                new Update()
                        .set("avgRating", average)
                        .set("reviewCount", count)
                        .set("updatedAt", Instant.now()),
                Facility.class
        );

        if (result.getMatchedCount() != 1) {

            throw new AppException(
                    HttpStatus.CONFLICT,
                    "FACILITY_RATING_UPDATE_FAILED",
                    "Không thể cập nhật điểm đánh giá"
            );
        }
    }

    // Kiem tra unique index chong danh gia trung
    private void verifyReviewIndex() {

        for (Document index : mongoTemplate
                .getCollection("reviews")
                .listIndexes()) {

            if (Boolean.TRUE.equals(index.get("unique"))
                    && new Document("bookingId", 1)
                            .equals(index.get("key"))
                    && index.get("partialFilterExpression") == null
                    && !Boolean.TRUE.equals(index.get("sparse"))) {

                return;
            }
        }

        throw new AppException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "REVIEW_INDEX_NOT_AVAILABLE",
                "Database chưa có unique index chống đánh giá trùng"
        );
    }
}
