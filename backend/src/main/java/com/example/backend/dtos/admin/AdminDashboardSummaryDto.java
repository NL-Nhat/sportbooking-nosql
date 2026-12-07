package com.example.backend.dtos.admin;

import com.example.backend.dtos.ownerapp.OwnerApplicationDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminDashboardSummaryDto {

    private UserStats users;

    private OwnerApplicationStats ownerApplications;

    private FacilityStats facilities;

    private CategoryStats categories;

    private ReviewStats reviews;

    private ComplaintStats complaints;

    private List<OwnerApplicationDto> recentPendingApplications;

    private List<AdminFacilityDto> recentPendingFacilities;

    private List<AdminComplaintDto> recentOpenComplaints;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserStats {
        private long total;
        private long customerCount;
        private long ownerCount;
        private long adminCount;
        private long activeCount;
        private long inactiveCount;
        private long bannedCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerApplicationStats {
        private long total;
        private long pending;
        private long approved;
        private long rejected;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FacilityStats {
        private long total;
        private long pending;
        private long approved;
        private long rejected;
        private long suspended;
        private long inactive;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryStats {
        private long total;
        private long active;
        private long inactive;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReviewStats {
        private long total;
        private long visible;
        private long hidden;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ComplaintStats {
        private long total;
        private long open;
        private long inProgress;
        private long resolved;
        private long rejected;
        private long closed;
        private long pendingAction;
    }
}
