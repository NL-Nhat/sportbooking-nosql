package com.example.backend;

import com.example.backend.dtos.admin.AdminComplaintDto;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto;
import com.example.backend.dtos.admin.AdminFacilityDto;
import com.example.backend.dtos.admin.AdminUserDto;
import com.example.backend.dtos.admin.ResolveComplaintRequest;
import com.example.backend.dtos.admin.UpdateUserStatusRequest;
import com.example.backend.dtos.auth.ChangePasswordRequest;
import com.example.backend.dtos.auth.ForgotPasswordRequest;
import com.example.backend.dtos.auth.LoginRequest;
import com.example.backend.dtos.auth.RegisterRequest;
import com.example.backend.dtos.auth.ResetPasswordRequest;
import com.example.backend.dtos.category.SportsCategoryDto;
import com.example.backend.dtos.category.UpsertCategoryRequest;
import com.example.backend.dtos.facility.CreateFacilityRequest;
import com.example.backend.dtos.favorite.CreateFavoriteRequest;
import com.example.backend.dtos.favorite.FavoriteDto;
import com.example.backend.dtos.ownerapp.CreateOwnerApplicationRequest;
import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import com.example.backend.dtos.ownerapp.RejectReasonRequest;
import com.example.backend.dtos.review.OwnerReviewDto;
import com.example.backend.dtos.user.UpdateProfileRequest;
import com.example.backend.dtos.user.UserProfileDto;
import com.example.backend.exceptions.AppException;
import com.example.backend.models.Complaint;
import com.example.backend.models.Facility;
import com.example.backend.models.Review;
import com.example.backend.models.User;
import com.example.backend.models.embedded.Address;
import com.example.backend.models.embedded.ApplicationDocument;
import com.example.backend.repositories.AuthSessionRepository;
import com.example.backend.repositories.ComplaintRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.FavoriteRepository;
import com.example.backend.repositories.NotificationRepository;
import com.example.backend.repositories.OwnerApplicationRepository;
import com.example.backend.repositories.PasswordResetTokenRepository;
import com.example.backend.repositories.ReviewRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.services.AdminCategoryService;
import com.example.backend.services.AdminComplaintService;
import com.example.backend.services.AdminDashboardService;
import com.example.backend.services.AdminFacilityService;
import com.example.backend.services.AdminReviewService;
import com.example.backend.services.AdminUserService;
import com.example.backend.services.AuthService;
import com.example.backend.services.FavoriteService;
import com.example.backend.services.NotificationService;
import com.example.backend.services.OwnerApplicationService;
import com.example.backend.services.OwnerFacilityService;
import com.example.backend.services.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.mongodb.uri=mongodb://localhost:27017/sportbooking_member3_test_db",
        "spring.mongodb.database=sportbooking_member3_test_db",
        "spring.data.mongodb.uri=mongodb://localhost:27017/sportbooking_member3_test_db",
        "spring.data.mongodb.database=sportbooking_member3_test_db"
})
class Member3ApiTests {

    @Autowired private AuthService authService;
    @Autowired private UserService userService;
    @Autowired private AdminCategoryService adminCategoryService;
    @Autowired private OwnerApplicationService ownerApplicationService;
    @Autowired private OwnerFacilityService ownerFacilityService;
    @Autowired private AdminFacilityService adminFacilityService;
    @Autowired private AdminUserService adminUserService;
    @Autowired private AdminReviewService adminReviewService;
    @Autowired private AdminComplaintService adminComplaintService;
    @Autowired private FavoriteService favoriteService;
    @Autowired private NotificationService notificationService;
    @Autowired private AdminDashboardService adminDashboardService;

    @Autowired private UserRepository userRepository;
    @Autowired private AuthSessionRepository authSessionRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private SportsCategoryRepository sportsCategoryRepository;
    @Autowired private OwnerApplicationRepository ownerApplicationRepository;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ComplaintRepository complaintRepository;
    @Autowired private FavoriteRepository favoriteRepository;
    @Autowired private NotificationRepository notificationRepository;

    @BeforeEach
    void cleanDb() {
        notificationRepository.deleteAll();
        favoriteRepository.deleteAll();
        complaintRepository.deleteAll();
        reviewRepository.deleteAll();
        facilityRepository.deleteAll();
        ownerApplicationRepository.deleteAll();
        sportsCategoryRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void fullMember3WorkflowEndToEnd() {
        // 0. Register Admin & Customer
        authService.register(new RegisterRequest("Admin Test", "admin@test.com", "123456", "0901111111"));
        User adminUser = userRepository.findByEmail("admin@test.com").orElseThrow();
        adminUser.setRoles(List.of("ADMIN"));
        userRepository.save(adminUser);

        authService.register(new RegisterRequest("Customer Test", "customer@test.com", "123456", "0902222222"));

        String adminBearer = "Bearer " + authService.login(new LoginRequest("admin@test.com", "123456"), "127.0.0.1", "JUnit")
                .getResponse().getAccessToken();
        String customerBearer = "Bearer " + authService.login(new LoginRequest("customer@test.com", "123456"), "127.0.0.1", "Chrome Windows")
                .getResponse().getAccessToken();

        // STEP 1: Profile, Avatar URL, Sessions, Change Password, Forgot/Reset Password
        UserProfileDto profile = userService.getCurrentProfile(customerBearer);
        assertEquals("Customer Test", profile.getFullName());

        UserProfileDto updatedProfile = userService.updateCurrentProfile(customerBearer, UpdateProfileRequest.builder()
                .fullName("Customer Updated")
                .phone("0903333333")
                .address(Address.builder().province("Đà Nẵng").district("Hải Châu").ward("Hòa Cường Bắc").detail("100 2/9").build())
                .build());
        assertEquals("Customer Updated", updatedProfile.getFullName());
        assertEquals("0903333333", updatedProfile.getPhone());

        // Duplicate phone must throw 409 CONFLICT
        final String bearerForDupCheck = customerBearer;
        AppException dupPhoneEx = assertThrows(AppException.class, () ->
                userService.updateCurrentProfile(bearerForDupCheck, UpdateProfileRequest.builder().phone("0901111111").build()));
        assertEquals(409, dupPhoneEx.getStatus().value());

        // Change password
        authService.changePassword(customerBearer, new ChangePasswordRequest("123456", "654321"));
        assertThrows(AppException.class, () -> authService.login(new LoginRequest("customer@test.com", "123456"), "127.0.0.1", "JUnit"));

        // Forgot + Reset password
        String resetToken = authService.requestPasswordReset(new ForgotPasswordRequest("customer@test.com"));
        assertNotNull(resetToken);
        authService.resetPassword(new ResetPasswordRequest(resetToken, "123456"));
        customerBearer = "Bearer " + authService.login(new LoginRequest("customer@test.com", "123456"), "127.0.0.1", "Chrome Windows")
                .getResponse().getAccessToken();

        // STEP 2: Admin Sports Categories CRUD
        SportsCategoryDto cat = adminCategoryService.createCategory(adminBearer, UpsertCategoryRequest.builder()
                .code("football")
                .name("Bóng đá")
                .description("Sân bóng đá mini")
                .icon("football")
                .build());
        assertEquals("FOOTBALL", cat.getCode());
        assertEquals("ACTIVE", cat.getStatus());

        assertThrows(AppException.class, () -> adminCategoryService.createCategory(adminBearer, UpsertCategoryRequest.builder()
                .code("FOOTBALL").name("Trùng mã").build()));

        SportsCategoryDto hiddenCat = adminCategoryService.updateCategoryStatus(adminBearer, cat.getId(), "INACTIVE");
        assertEquals("INACTIVE", hiddenCat.getStatus());
        adminCategoryService.updateCategoryStatus(adminBearer, cat.getId(), "ACTIVE");

        // STEP 3: Owner Application (Customer submits -> Admin approves -> User becomes OWNER)
        OwnerApplicationDto app = ownerApplicationService.submitApplication(customerBearer, CreateOwnerApplicationRequest.builder()
                .businessName("CLB Thể Thao Đà Nẵng")
                .contactPhone("0903333333")
                .businessAddress(Address.builder().province("Đà Nẵng").district("Cẩm Lệ").ward("Hòa Xuân").detail("10 Nguyễn Phước Lan").build())
                .documents(List.of(ApplicationDocument.builder()
                        .fileUrl("/uploads/test_gpkd.jpg")
                        .fileName("test_gpkd.jpg")
                        .documentType("BUSINESS_LICENSE")
                        .build()))
                .build());
        assertEquals("PENDING", app.getStatus());
        assertEquals("PENDING", userService.getCurrentProfile(customerBearer).getOwnerStatus());

        // Admin approves application
        OwnerApplicationDto approvedApp = ownerApplicationService.approveApplication(adminBearer, app.getId());
        assertEquals("APPROVED", approvedApp.getStatus());
        UserProfileDto nowOwner = userService.getCurrentProfile(customerBearer);
        assertTrue(nowOwner.getRoles().contains("OWNER"));
        assertEquals("APPROVED", nowOwner.getOwnerStatus());

        // STEP 4: Owner creates Facility (PENDING) -> Admin approves Facility (APPROVED)
        var createdFac = ownerFacilityService.createFacility(customerBearer, CreateFacilityRequest.builder()
                .name("Sân Cẩm Lệ Arena")
                .description("Cụm sân chuẩn FIFA")
                .address(Address.builder().province("Đà Nẵng").district("Cẩm Lệ").ward("Hòa Xuân").detail("10 Nguyễn Phước Lan").build())
                .amenities(List.of("PARKING", "WIFI"))
                .build());
        assertEquals("PENDING", createdFac.getStatus());

        AdminFacilityDto approvedFac = adminFacilityService.approveFacility(adminBearer, createdFac.getId());
        assertEquals("APPROVED", approvedFac.getStatus());

        // STEP 6: Admin Review Moderation + auto-recalculate Facility avgRating & reviewCount
        Review r1 = reviewRepository.save(Review.builder()
                .bookingId("672a1b2c3d4e5f6071829301")
                .customerId(nowOwner.getId())
                .facilityId(approvedFac.getId())
                .courtId("672a1b2c3d4e5f6071829302")
                .rating(5)
                .content("Sân tuyệt vời")
                .status("VISIBLE")
                .createdAt(Instant.now())
                .build());
        Review r2 = reviewRepository.save(Review.builder()
                .bookingId("672a1b2c3d4e5f6071829303")
                .customerId(nowOwner.getId())
                .facilityId(approvedFac.getId())
                .courtId("672a1b2c3d4e5f6071829302")
                .rating(1)
                .content("Spam review vi phạm")
                .status("VISIBLE")
                .createdAt(Instant.now())
                .build());

        OwnerReviewDto hiddenRev = adminReviewService.updateReviewStatus(adminBearer, r2.getId(), "HIDDEN");
        assertEquals("HIDDEN", hiddenRev.getStatus());
        Facility reloadedFac = facilityRepository.findById(approvedFac.getId()).orElseThrow();
        assertEquals(5.0, reloadedFac.getAvgRating());
        assertEquals(1, reloadedFac.getReviewCount());

        // STEP 7: Admin Complaint Resolution
        Complaint comp = complaintRepository.save(Complaint.builder()
                .userId(nowOwner.getId())
                .facilityId(approvedFac.getId())
                .subject("Đèn sân mờ")
                .content("Đèn sân buổi tối bị nhấp nháy")
                .status("OPEN")
                .createdAt(Instant.now())
                .build());

        AdminComplaintDto resolvedComp = adminComplaintService.resolveComplaint(
                adminBearer,
                comp.getId(),
                ResolveComplaintRequest.builder()
                        .status("RESOLVED")
                        .decision("Hoàn 50% phí sân")
                        .note("Đã xác minh và xử lý thỏa đáng cho khách hàng")
                        .build()
        );
        assertEquals("RESOLVED", resolvedComp.getStatus());
        assertNotNull(resolvedComp.getAdminResolution());
        assertEquals("Hoàn 50% phí sân", resolvedComp.getAdminResolution().getDecision());

        // STEP 8: Favorites
        FavoriteDto fav = favoriteService.addFavorite(customerBearer, new CreateFavoriteRequest("FACILITY", approvedFac.getId()));
        assertEquals("FACILITY", fav.getTargetType());
        assertNotNull(fav.getTarget());
        assertEquals("Sân Cẩm Lệ Arena", fav.getTarget().getName());
        assertEquals(1, favoriteService.getMyFavorites(customerBearer, "FACILITY").size());
        Map<String, Object> check = favoriteService.checkFavorite(customerBearer, "FACILITY", approvedFac.getId());
        assertEquals(true, check.get("favorited"));
        favoriteService.deleteFavorite(customerBearer, fav.getId());
        assertEquals(0, favoriteService.getMyFavorites(customerBearer, "FACILITY").size());

        // STEP 9: Notifications & Admin Dashboard Summary
        long unread = notificationService.getUnreadCount(customerBearer);
        assertTrue(unread >= 3); // Owner app approved + Facility approved + Complaint resolved
        var notifs = notificationService.getMyNotifications(customerBearer, null, 0, 20);
        assertTrue(notifs.getItems().size() >= 3);
        notificationService.markAsRead(customerBearer, notifs.getItems().get(0).getId());
        assertEquals(unread - 1, notificationService.getUnreadCount(customerBearer));
        notificationService.markAllAsRead(customerBearer);
        assertEquals(0, notificationService.getUnreadCount(customerBearer));

        AdminDashboardSummaryDto summary = adminDashboardService.getSummary(adminBearer);
        assertEquals(2, summary.getUsers().getTotal());
        assertEquals(1, summary.getOwnerApplications().getApproved());
        assertEquals(1, summary.getFacilities().getApproved());
        assertEquals(1, summary.getCategories().getActive());
        assertEquals(2, summary.getReviews().getTotal());
        assertEquals(1, summary.getReviews().getHidden());
        assertEquals(1, summary.getComplaints().getResolved());

        // STEP 5: Admin User Lock (cannot lock self + revokes sessions of banned user)
        assertThrows(AppException.class, () -> adminUserService.updateUserStatus(
                adminBearer, adminUser.getId(), new UpdateUserStatusRequest("BANNED", "test")
        ));
        AdminUserDto bannedUser = adminUserService.updateUserStatus(
                adminBearer, nowOwner.getId(), new UpdateUserStatusRequest("BANNED", "Vi phạm quy định")
        );
        assertEquals("BANNED", bannedUser.getStatus());
        assertEquals(0, authSessionRepository.findByUserIdAndRevokedAtIsNull(nowOwner.getId()).size());
    }
}
