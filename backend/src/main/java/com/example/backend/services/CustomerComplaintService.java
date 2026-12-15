
package com.example.backend.services;

import com.example.backend.dtos.complaint.CreateCustomerComplaintRequest;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.security.AuthHelper;

import lombok.RequiredArgsConstructor;

import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CustomerComplaintService {

    private final AuthHelper authHelper;

    private final MongoTemplate mongoTemplate;

    private final FileUploadService fileUploadService;

    // Khach hang gui khieu nai
    public Complaint createComplaint(
            String authorizationHeader,
            CreateCustomerComplaintRequest request
    ) {

        User customer = authHelper.authenticateCustomer(
                authorizationHeader
        );

        // Kiem tra quyen CUSTOMER
        if (customer.getRoles() == null
                || !customer.getRoles().contains("CUSTOMER")) {

            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_CUSTOMER_ONLY",
                    "Chỉ khách hàng được gửi khiếu nại"
            );
        }

        validateRequest(request);

        String bookingId = new ObjectId(
                request.bookingId()
        ).toHexString();

        // Tim don dat san
        Booking booking = mongoTemplate.findById(
                bookingId,
                Booking.class
        );

        // Chi duoc khieu nai don cua chinh minh
        if (booking == null
                || !Objects.equals(
                        booking.getCustomerId(),
                        customer.getId()
                )) {

            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "BOOKING_NOT_FOUND",
                    "Không tìm thấy đơn đặt sân"
            );
        }

        // Lay co so tu don dat san
        Facility facility = booking.getFacilityId() == null
                ? null
                : mongoTemplate.findById(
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

        validateImages(request.images());

        Instant now = Instant.now();

        // Tao khieu nai moi
        Complaint complaint = Complaint.builder()

                .userId(customer.getId())

                .bookingId(bookingId)

                .facilityId(facility.getId())

                .subject(request.subject().trim())

                .content(request.content().trim())

                .images(request.images() == null
                        ? List.of()
                        : List.copyOf(request.images()))

                .status("OPEN")

                .createdAt(now)

                .updatedAt(now)

                .build();

        return mongoTemplate.insert(complaint);
    }

    // Kiem tra du lieu dau vao
    private void validateRequest(
            CreateCustomerComplaintRequest request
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

        if (request.subject() == null
                || request.subject().isBlank()
                || request.subject().trim().length() > 150) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMPLAINT_SUBJECT",
                    "Tiêu đề phải từ 1 đến 150 ký tự"
            );
        }

        if (request.content() == null
                || request.content().isBlank()
                || request.content().trim().length() > 2000) {

            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMPLAINT_CONTENT",
                    "Nội dung phải từ 1 đến 2000 ký tự"
            );
        }
    }

    // Kiem tra anh minh chung
    private void validateImages(List<String> images) {

        if (images == null || images.isEmpty()) {
            return;
        }

        // Toi da 5 anh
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

            // Kiem tra dinh dang duong dan anh
            if (image == null
                    || image.length() > 255
                    || !image.matches(
                        "^/uploads/[0-9]{13}_[a-f0-9]{6}_[a-z0-9._-]+\\.(jpg|jpeg|png|webp|gif)$"
                    )) {

                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_COMPLAINT_IMAGE",
                        "Đường dẫn ảnh không hợp lệ"
                );
            }

            String fileName = image.substring(
                    "/uploads/".length()
            );

            Path imagePath = uploadDir
                    .resolve(fileName)
                    .normalize();

            // Kiem tra file ton tai
            if (!imagePath.startsWith(uploadDir)
                    || !Files.isRegularFile(
                            imagePath,
                            LinkOption.NOFOLLOW_LINKS
                    )) {

                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "COMPLAINT_IMAGE_NOT_FOUND",
                        "Không tìm thấy ảnh minh chứng"
                );
            }
        }
    }
}
