package com.example.backend.services;

import com.example.backend.dtos.booking.OwnerBookingDto.CustomerSummary;
import com.example.backend.dtos.booking.OwnerBookingDto.FacilitySummary;
import com.example.backend.dtos.complaint.OwnerComplaintDto;
import com.example.backend.dtos.response.ApiErrorResponse.FieldErrorDetail;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Booking;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.User;
import com.example.backend.models.embedded.ComplaintResponse;
import com.example.backend.repositories.BookingRepository;
import com.example.backend.repositories.ComplaintRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OwnerComplaintService {

    private final ComplaintRepository complaintRepository;
    private final FacilityRepository facilityRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    public List<OwnerComplaintDto> getOwnerComplaints(
            String authorizationHeader,
            String facilityId,
            String status
    ) {
        User owner = authenticateOwner(authorizationHeader);

        List<Facility> ownedFacilities = facilityRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
        if (ownedFacilities.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Facility> facilitiesById = new HashMap<>();
        for (Facility facility : ownedFacilities) {
            if (facility.getId() != null) {
                facilitiesById.put(facility.getId(), facility);
            }
        }

        String normalizedFacilityId = facilityId != null ? facilityId.trim() : "";
        Set<String> targetFacilityIds;
        if (!normalizedFacilityId.isEmpty()) {
            if (!facilitiesById.containsKey(normalizedFacilityId)) {
                throw new AppException(
                        HttpStatus.NOT_FOUND,
                        "FACILITY_NOT_FOUND",
                        "Không tìm thấy cơ sở thể thao thuộc quyền sở hữu của bạn"
                );
            }
            targetFacilityIds = Collections.singleton(normalizedFacilityId);
        } else {
            targetFacilityIds = facilitiesById.keySet();
        }

        List<Complaint> complaints = complaintRepository.findByFacilityIdInOrderByCreatedAtDesc(targetFacilityIds);
        if (complaints.isEmpty()) {
            return Collections.emptyList();
        }

        String normalizedStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        if (!normalizedStatus.isEmpty() && !"ALL".equals(normalizedStatus)) {
            complaints = complaints.stream()
                    .filter(c -> c.getStatus() != null && normalizedStatus.equalsIgnoreCase(c.getStatus()))
                    .collect(Collectors.toList());
        }

        if (complaints.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> userIds = new LinkedHashSet<>();
        Set<String> bookingIds = new LinkedHashSet<>();
        for (Complaint complaint : complaints) {
            if (complaint.getUserId() != null) {
                userIds.add(complaint.getUserId());
            }
            if (complaint.getBookingId() != null) {
                bookingIds.add(complaint.getBookingId());
            }
        }

        Map<String, User> usersById = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User u : userRepository.findAllById(userIds)) {
                if (u.getId() != null) {
                    usersById.put(u.getId(), u);
                }
            }
        }

        Map<String, Booking> bookingsById = new HashMap<>();
        if (!bookingIds.isEmpty()) {
            for (Booking b : bookingRepository.findAllById(bookingIds)) {
                if (b.getId() != null) {
                    bookingsById.put(b.getId(), b);
                }
            }
        }

        List<OwnerComplaintDto> result = new ArrayList<>(complaints.size());
        for (Complaint complaint : complaints) {
            User customer = usersById.get(complaint.getUserId());
            Facility facility = facilitiesById.get(complaint.getFacilityId());
            Booking booking = bookingsById.get(complaint.getBookingId());
            result.add(toDto(complaint, customer, facility, booking));
        }

        return result;
    }

    public OwnerComplaintDto respondToComplaint(
            String authorizationHeader,
            String complaintId,
            String content
    ) {
        User owner = authenticateOwner(authorizationHeader);

        if (complaintId == null || complaintId.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT_ID", "Mã khiếu nại không hợp lệ");
        }

        String trimmedContent = content != null ? content.trim().replaceAll("\\s+", " ") : "";
        if (trimmedContent.isEmpty()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Nội dung phản hồi giải trình khiếu nại không được để trống",
                    Collections.singletonList(new FieldErrorDetail("content", "REQUIRED", "Vui lòng nhập nội dung giải trình"))
            );
        }
        if (trimmedContent.length() > 1500) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Nội dung giải trình không được vượt quá 1500 ký tự",
                    Collections.singletonList(new FieldErrorDetail("content", "INVALID_LENGTH", "Nội dung giải trình tối đa 1500 ký tự"))
            );
        }

        Complaint complaint = complaintRepository.findById(complaintId.trim())
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "COMPLAINT_NOT_FOUND",
                        "Không tìm thấy khiếu nại"
                ));

        Facility facility = complaint.getFacilityId() != null
                ? facilityRepository.findById(complaint.getFacilityId()).orElse(null)
                : null;

        if (facility == null || !owner.getId().equals(facility.getOwnerId())) {
            throw new AppException(
                    HttpStatus.NOT_FOUND,
                    "COMPLAINT_NOT_FOUND",
                    "Không tìm thấy khiếu nại thuộc cơ sở của bạn"
            );
        }

        Instant now = Instant.now();
        ComplaintResponse responseObj = ComplaintResponse.builder()
                .content(trimmedContent)
                .respondedBy(owner.getId())
                .respondedAt(now)
                .build();

        complaint.setResponse(responseObj);
        if ("OPEN".equalsIgnoreCase(complaint.getStatus()) || complaint.getStatus() == null) {
            complaint.setStatus("IN_PROGRESS");
        }
        complaint.setUpdatedAt(now);

        Complaint saved = complaintRepository.save(complaint);

        User customer = saved.getUserId() != null
                ? userRepository.findById(saved.getUserId()).orElse(null)
                : null;
        Booking booking = saved.getBookingId() != null
                ? bookingRepository.findById(saved.getBookingId()).orElse(null)
                : null;

        return toDto(saved, customer, facility, booking);
    }

    private OwnerComplaintDto toDto(
            Complaint complaint,
            User customer,
            Facility facility,
            Booking booking
    ) {
        CustomerSummary customerSummary = customer != null
                ? CustomerSummary.builder()
                        .id(customer.getId())
                        .mongoId(customer.getId())
                        .fullName(customer.getFullName())
                        .email(customer.getEmail())
                        .phone(customer.getPhone())
                        .avatar(customer.getAvatar())
                        .build()
                : null;

        FacilitySummary facilitySummary = facility != null
                ? FacilitySummary.builder()
                        .id(facility.getId())
                        .mongoId(facility.getId())
                        .name(facility.getName())
                        .build()
                : null;

        return OwnerComplaintDto.builder()
                .id(complaint.getId())
                .mongoId(complaint.getId())
                .userId(complaint.getUserId())
                .user(customerSummary)
                .bookingId(complaint.getBookingId())
                .bookingCode(booking != null ? booking.getBookingCode() : null)
                .facilityId(complaint.getFacilityId())
                .facility(facilitySummary)
                .subject(complaint.getSubject())
                .content(complaint.getContent())
                .images(complaint.getImages() != null ? complaint.getImages() : Collections.emptyList())
                .response(complaint.getResponse())
                .ownerResponse(complaint.getResponse())
                .status(complaint.getStatus())
                .createdAt(complaint.getCreatedAt())
                .updatedAt(complaint.getUpdatedAt())
                .build();
    }

    private User authenticateOwner(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Vui lòng đăng nhập để tiếp tục"
            );
        }

        String accessToken = authorizationHeader.substring(7).trim();
        String userId = jwtUtil.extractUserId(accessToken);
        if (userId == null || userId.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_ACCESS_TOKEN",
                    "Access token không hợp lệ hoặc đã hết hạn"
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "USER_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản"
                ));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Tài khoản của bạn đã bị khóa hoặc ngừng hoạt động"
            );
        }

        List<String> roles = user.getRoles() != null ? user.getRoles() : Collections.emptyList();
        if (!roles.contains("OWNER")) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN_OWNER_ONLY",
                    "Bạn không có quyền Chủ sân (OWNER) để truy cập tài nguyên này"
            );
        }

        return user;
    }
}
