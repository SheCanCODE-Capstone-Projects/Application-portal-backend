package com.igirerwanda.application_portal_backend.admin.controller;

import com.igirerwanda.application_portal_backend.admin.service.AdminService;
import com.igirerwanda.application_portal_backend.application.repository.ApplicationRepository;
import com.igirerwanda.application_portal_backend.cohort.repository.CohortRepository;
import com.igirerwanda.application_portal_backend.common.enums.ApplicationStatus;
import com.igirerwanda.application_portal_backend.user.repository.UserRepository;
import com.igirerwanda.application_portal_backend.me.service.MasterDataService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final ApplicationRepository applicationRepo;
    private final CohortRepository cohortRepo;
    private final UserRepository userRepo;
    private final AdminService adminService;

    // --- NEW: Inject MasterDataService ---
    private final MasterDataService masterDataService;

    @GetMapping("/stats")
    public ResponseEntity<?> getStats() {

        long totalApplicants = applicationRepo.count();
        long activeCohorts = cohortRepo.count();
        long systemRejects = applicationRepo.countByIsSystemRejectedTrue();
        long successfulRegisters = userRepo.count();
        long duplicateApplications = applicationRepo.countDuplicateRejections();

        // --- NEW: Get the total synchronized candidates directly from the Master DB ---
        long synchronizedUsers = masterDataService.countSynchronizedUsers();

        // 2. Graph Data: Applications by Day
        List<Object[]> dailyDataRaw = applicationRepo.countApplicationsByDay();

        List<Map<String, Object>> dailyTrend = dailyDataRaw.stream().map(record -> Map.of(
                "date", record[0].toString(),
                "count", record[1]
        )).toList();

        // 3. Graph Data: Status by Cohort
        List<Object[]> cohortDataRaw = applicationRepo.countApplicationsByCohortAndStatus();
        Map<String, Map<String, Long>> cohortStatsMap = new HashMap<>();

        for (Object[] row : cohortDataRaw) {
            String cohortName = (String) row[0];
            String status = ((ApplicationStatus) row[1]).name();
            Long count = (Long) row[2];

            cohortStatsMap.putIfAbsent(cohortName, new HashMap<>());
            cohortStatsMap.get(cohortName).put(status, count);
        }

        // Flatten for frontend chart
        List<Map<String, Object>> cohortBreakdown = new ArrayList<>();
        cohortStatsMap.forEach((name, stats) -> {
            Map<String, Object> item = new HashMap<>();
            item.put("name", name);
            item.put("ACCEPTED", stats.getOrDefault("ACCEPTED", 0L) + stats.getOrDefault("APPROVED", 0L));
            item.put("REJECTED", stats.getOrDefault("REJECTED", 0L));
            item.put("PENDING", stats.getOrDefault("PENDING", 0L) + stats.getOrDefault("PENDING_REVIEW", 0L));
            cohortBreakdown.add(item);
        });

        String rejectsTrend = (totalApplicants == 0)
                ? "0% Rate"
                : Math.round((double) systemRejects / totalApplicants * 100) + "% Rate";

        return ResponseEntity.ok(Map.of("data", Map.of(
                "totalApplicants", totalApplicants,
                "activeCohorts", activeCohorts,
                "systemRejects", systemRejects,
                "successfulRegisters", successfulRegisters,
                "duplicateRejections", duplicateApplications,
                "synchronizedUsers", synchronizedUsers, // <-- NEW: Added to response payload
                "charts", Map.of(
                        "dailyTrend", dailyTrend,
                        "cohortBreakdown", cohortBreakdown
                ),
                "trends", Map.of(
                        "applicants", "+5%",
                        "cohorts", "Active",
                        "rejects", rejectsTrend,
                        "registers", "Total Users"
                )
        )));
    }

    @GetMapping("/system/health")
    public ResponseEntity<?> getSystemHealth() {
        Map<String, Object> healthData = adminService.getSystemHealthData();
        return ResponseEntity.ok(Map.of(
                "status", "success",
                "data", healthData
        ));
    }
}