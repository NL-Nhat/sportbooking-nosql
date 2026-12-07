package com.example.backend.services;

import com.example.backend.dtos.admin.AdminComplaintDto;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.CategoryStats;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.ComplaintStats;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.FacilityStats;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.OwnerApplicationStats;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.ReviewStats;
import com.example.backend.dtos.admin.AdminDashboardSummaryDto.UserStats;
import com.example.backend.dtos.admin.AdminFacilityDto;
import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import com.example.backend.models.User;
import com.example.backend.repositories.ComplaintRepository;
import com.example.backend.repositories.FacilityRepository;
import com.example.backend.repositories.OwnerApplicationRepository;
import com.example.backend.repositories.ReviewRepository;
import com.example.backend.repositories.SportsCategoryRepository;
import com.example.backend.repositories.UserRepository;
import com.example.backend.security.AuthHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private final UserRepository userRepository;
    private final OwnerApplicationRepository ownerApplicationRepository;
    private final FacilityRepository facilityRepository;
    private final SportsCategoryRepository sportsCategoryRepository;
    private final ReviewRepository reviewRepository;
    private final ComplaintRepository complaintRepository;
    private final OwnerApplicationService ownerApplicationService;
    private final AdminFacilityService adminFacilityService;
    private final AdminComplaintService adminComplaintService;
    private final AuthHelper authHelper;

    public AdminDashboardSummaryDto getSummary(String authorizationHeader) {
        authHelper.authenticateAdmin(authorizationHeader);

        // 1. User stats
        List<User> allUsers = userRepository.findAll();
        long customerOnlyCount = 0;
        long ownerCount = 0;
        long adminCount = 0;
        long activeCount = 0;
        long inactiveCount = 0;
        long bannedCount = 0;

        for (User u : allUsers) {
            List<String> roles = u.getRoles() != null ? u.getRoles() : Collections.emptyList();
            if (roles.contains("ADMIN")) {
                adminCount++;
            } else if (roles.contains("OWNER")) {
                ownerCount++;
            } else if (roles.contains("CUSTOMER")) {
                customerOnlyCount++;
            }

            if ("ACTIVE".equalsIgnoreCase(u.getStatus())) {
                activeCount++;
            } else if ("BANNED".equalsIgnoreCase(u.getStatus())) {
                bannedCount++;
            } else {
                inactiveCount++;
            }
        }

        UserStats userStats = UserStats.builder()
                .total(allUsers.size())
                .customerCount(customerOnlyCount)
                .ownerCount(ownerCount)
                .adminCount(adminCount)
                .activeCount(activeCount)
                .inactiveCount(inactiveCount)
                .bannedCount(bannedCount)
                .build();

        // 2. Owner application stats
        long appPending = ownerApplicationRepository.countByStatus("PENDING");
        long appApproved = ownerApplicationRepository.countByStatus("APPROVED");
        long appRejected = ownerApplicationRepository.countByStatus("REJECTED");
        OwnerApplicationStats ownerAppStats = OwnerApplicationStats.builder()
                .total(ownerApplicationRepository.count())
                .pending(appPending)
                .approved(appApproved)
                .rejected(appRejected)
                .build();

        // 3. Facility stats
        long facPending = facilityRepository.countByStatus("PENDING");
        long facApproved = facilityRepository.countByStatus("APPROVED");
        long facRejected = facilityRepository.countByStatus("REJECTED");
        long facSuspended = facilityRepository.countByStatus("SUSPENDED");
        long facInactive = facilityRepository.countByStatus("INACTIVE");
        FacilityStats facilityStats = FacilityStats.builder()
                .total(facilityRepository.count())
                .pending(facPending)
                .approved(facApproved)
                .rejected(facRejected)
                .suspended(facSuspended)
                .inactive(facInactive)
                .build();

        // 4. Category stats
        long catActive = sportsCategoryRepository.countByStatus("ACTIVE");
        long catInactive = sportsCategoryRepository.countByStatus("INACTIVE");
        CategoryStats categoryStats = CategoryStats.builder()
                .total(sportsCategoryRepository.count())
                .active(catActive)
                .inactive(catInactive)
                .build();

        // 5. Review stats
        long revVisible = reviewRepository.countByStatus("VISIBLE");
        long revHidden = reviewRepository.countByStatus("HIDDEN");
        ReviewStats reviewStats = ReviewStats.builder()
                .total(reviewRepository.count())
                .visible(revVisible)
                .hidden(revHidden)
                .build();

        // 6. Complaint stats
        long compOpen = complaintRepository.countByStatus("OPEN");
        long compInProgress = complaintRepository.countByStatus("IN_PROGRESS");
        long compResolved = complaintRepository.countByStatus("RESOLVED");
        long compRejected = complaintRepository.countByStatus("REJECTED");
        long compClosed = complaintRepository.countByStatus("CLOSED");
        ComplaintStats complaintStats = ComplaintStats.builder()
                .total(complaintRepository.count())
                .open(compOpen)
                .inProgress(compInProgress)
                .resolved(compResolved)
                .rejected(compRejected)
                .closed(compClosed)
                .pendingAction(compOpen + compInProgress)
                .build();

        // 7. Recent queues
        List<OwnerApplicationDto> recentPendingApps = ownerApplicationService
                .getAdminApplications(authorizationHeader, "PENDING", null, 0, 5)
                .getItems();

        List<AdminFacilityDto> recentPendingFacilities = adminFacilityService
                .getFacilities(authorizationHeader, "PENDING", null, 0, 5)
                .getItems();

        List<AdminComplaintDto> openList = adminComplaintService
                .getComplaints(authorizationHeader, "OPEN", null, 0, 5)
                .getItems();
        List<AdminComplaintDto> inProgressList = adminComplaintService
                .getComplaints(authorizationHeader, "IN_PROGRESS", null, 0, 5)
                .getItems();

        List<AdminComplaintDto> recentOpenComplaints = new ArrayList<>();
        recentOpenComplaints.addAll(openList);
        recentOpenComplaints.addAll(inProgressList);
        recentOpenComplaints = recentOpenComplaints.stream()
                .sorted((a, b) -> {
                    if (a.getCreatedAt() == null || b.getCreatedAt() == null) return 0;
                    return b.getCreatedAt().compareTo(a.getCreatedAt());
                })
                .limit(5)
                .collect(Collectors.toList());

        return AdminDashboardSummaryDto.builder()
                .users(userStats)
                .ownerApplications(ownerAppStats)
                .facilities(facilityStats)
                .categories(categoryStats)
                .reviews(reviewStats)
                .complaints(complaintStats)
                .recentPendingApplications(recentPendingApps)
                .recentPendingFacilities(recentPendingFacilities)
                .recentOpenComplaints(recentOpenComplaints)
                .build();
    }
}
