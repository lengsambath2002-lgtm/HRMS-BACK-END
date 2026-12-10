package com.kosign.bizweb_lms.service.overtime;

import com.kosign.bizweb_lms.dto.OvertimeBalanceResponseDto;
import com.kosign.bizweb_lms.utils.DurationFormatUtils;
import com.kosign.bizweb_lms.dto.OvertimeBalanceYearSummaryDto;
import com.kosign.bizweb_lms.dto.OvertimeBalanceYearSummaryResponseDto;
import com.kosign.bizweb_lms.dto.OvertimeBalanceYearSummarySimpleDto;
import com.kosign.bizweb_lms.dto.OvertimeBalanceUserYearSummaryDto;
import com.kosign.bizweb_lms.dto.OvertimeBalanceUserSummaryDto;
import com.kosign.bizweb_lms.dto.OvertimeBalanceMonthDetailDto;
import com.kosign.bizweb_lms.dto.UpdateJobTypeRequest;
import com.kosign.bizweb_lms.dto.UpdateOvertimeBalanceRequest;
import com.kosign.bizweb_lms.dto.InitializeOvertimeBalanceRequest;
import com.kosign.bizweb_lms.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.model.OvertimeBalance;
import com.kosign.bizweb_lms.model.Organization;
import com.kosign.bizweb_lms.model.User;
import com.kosign.bizweb_lms.model.status.JobType;
import com.kosign.bizweb_lms.repository.OvertimeBalanceRepository;
import com.kosign.bizweb_lms.repository.OverTimeRequestRepository;
import com.kosign.bizweb_lms.repository.OrganizationRepository;
import com.kosign.bizweb_lms.repository.UserRepository;
import com.kosign.bizweb_lms.service.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OvertimeBalanceService {

    private final OvertimeBalanceRepository overtimeBalanceRepository;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final UserService userService;
    private final com.kosign.bizweb_lms.tenant.CurrentCompany currentCompany;

    public static double getMonthlyLimitHours(JobType jobType) {
        return jobType == JobType.NON_SW ? 12.0 : 40.0;
    }

    /**
     * Verify that a user belongs to the logged-in admin's organization.
     * Throws IllegalArgumentException if the user doesn't belong to the same organization.
     */
    private void verifyUserBelongsToAdminOrganization(User targetUser) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        if (targetUser.getOrganization() == null) {
            throw new IllegalArgumentException("Target user has no organization.");
        }
        if (!loggedInUser.getOrganization().getId().equals(targetUser.getOrganization().getId())) {
            throw new IllegalArgumentException("User does not belong to your organization.");
        }
    }

    /**
     * Get overtime balance for the logged-in user by month and year.
     */
    public OvertimeBalanceResponseDto getOvertimeBalanceByMonthYear(int month, int year) {
        User user = userService.getLoggedInUser();
        return getOvertimeBalanceByUserAndMonthYear(user, month, year);
    }

    /**
     * Get overtime balance for a user by bizplayId (admin). Month and year from params.
     * Verifies that the user belongs to the logged-in admin's organization.
     */
    public OvertimeBalanceResponseDto getOvertimeBalanceByBizplayIdAndMonthYear(String bizplayId, int month, int year) {
        User user = currentCompany.ownUserByLoginId(bizplayId)
                .orElseThrow(() -> new NotFoundExceptionClass("User not found for bizplayId: " + bizplayId));
        verifyUserBelongsToAdminOrganization(user);
        return getOvertimeBalanceByUserAndMonthYear(user, month, year);
    }

    private OvertimeBalanceResponseDto getOvertimeBalanceByUserAndMonthYear(User user, int month, int year) {
        // Check if balance record exists for this month/year
        Optional<OvertimeBalance> opt = overtimeBalanceRepository.findByUserAndYearAndMonth(user, year, month);
        
        // Return null if no balance record found
        if (opt.isEmpty()) {
            return null;
        }
        
        // Balance record exists, calculate hoursUsed and sessionCount from approved overtime requests
        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate firstDayOfMonth = yearMonth.atDay(1);
        LocalDate lastDayOfMonth = yearMonth.atEndOfMonth();
        
        // Count approved overtime requests for this month/year
        int sessionCount = overTimeRequestRepository.countOTApprovedStatus(user.getId(), firstDayOfMonth, lastDayOfMonth);
        Integer totalMinutes = overTimeRequestRepository.countOTApprovedDuration(user.getId(), firstDayOfMonth, lastDayOfMonth);
        
        double hoursUsed = 0.0;
        String hoursUsedFormatted = DurationFormatUtils.formatHoursAndMinutes(0);
        if (totalMinutes != null && totalMinutes > 0) {
            hoursUsed = totalMinutes / 60.0;
            hoursUsedFormatted = DurationFormatUtils.formatHoursAndMinutes(totalMinutes);
        }
        
        // Get data from balance record
        OvertimeBalance ob = opt.get();
        Long balanceId = ob.getId();
        double limit = ob.getMonthlyLimitHours();
        JobType jobType = ob.getJobType();
        
        // Calculate remaining hours
        double remainingHours = Math.max(0.0, limit - hoursUsed);
        
        // Format remaining hours and monthly limit as "X hours Y minutes"
        String remainingHoursFormatted = DurationFormatUtils.formatDecimalHoursToHoursAndMinutes(remainingHours);
        String monthlyLimitHoursFormatted = DurationFormatUtils.formatDecimalHoursToHoursAndMinutes(limit);
        
        return OvertimeBalanceResponseDto.builder()
                .id(balanceId)
                .userId(user.getId())
                .bizplayId(user.getBizplayId())
                .jobType(jobType)
                .year(year)
                .month(month)
                .hoursUsed(hoursUsed)
                .sessionCount(sessionCount)
                .monthlyLimitHours(limit)
                .monthlyLimitHoursFormatted(monthlyLimitHoursFormatted)
                .hoursUsedFormatted(hoursUsedFormatted)
                .remainingHours(remainingHours)
                .remainingHoursFormatted(remainingHoursFormatted)
                .build();
    }

    /**
     * Initialize overtime balance for all users for the given year: one row per user per month (1–12)
     * with monthly_limit from user's job type.
     * Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests, not stored.
     * Skips months that already have a record for that user.
     */
    @Transactional
    public int initializeOvertimeBalanceByYear(int year) {
        InitializeOvertimeBalanceRequest req = new InitializeOvertimeBalanceRequest();
        req.setYear(year);
        return initializeOvertimeBalance(req);
    }

    /**
     * Initialize overtime_balance for a year, optionally for a single month, and optionally overriding
     * the monthly limit hours by job type (SW vs NON_SW).
     * Organization is automatically determined from the logged-in admin user.
     *
     * - If request.month is null: create rows for months 1..12
     * - If request.month is provided: create rows for that month only
     * - Organization: always uses logged-in admin's organization
     * - swMonthlyLimitHours/nonSwMonthlyLimitHours override the default limits (40/12)
     */
    @Transactional
    public int initializeOvertimeBalance(InitializeOvertimeBalanceRequest request) {
        if (request == null || request.getYear() == null) {
            throw new IllegalArgumentException("year is required");
        }
        int year = request.getYear();
        Integer monthParam = request.getMonth();
        if (monthParam != null && (monthParam < 1 || monthParam > 12)) {
            throw new IllegalArgumentException("month must be between 1 and 12");
        }

        Double swLimitOverride = request.getSwMonthlyLimitHours();
        Double nonSwLimitOverride = request.getNonSwMonthlyLimitHours();

        // Get organization from logged-in admin user
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization. Cannot initialize overtime balance.");
        }
        Organization organization = loggedInUser.getOrganization();
        String organizationId = organization.getId();

        // Get all users from the logged-in admin's organization
        List<User> users = userRepository.findByOrganization(organization);
        if (users.isEmpty()) {
            log.warn("No users found for organization: {}", organizationId);
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        int created = 0;

        int startMonth = monthParam != null ? monthParam : 1;
        int endMonth = monthParam != null ? monthParam : 12;

        for (User user : users) {
            JobType jobType = user.getJobType() != null ? user.getJobType() : JobType.SW;
            double defaultLimit = getMonthlyLimitHours(jobType);
            double limit = jobType == JobType.NON_SW
                    ? (nonSwLimitOverride != null ? nonSwLimitOverride : defaultLimit)
                    : (swLimitOverride != null ? swLimitOverride : defaultLimit);

            for (int month = startMonth; month <= endMonth; month++) {
                if (overtimeBalanceRepository.existsByUserAndYearAndMonth(user, year, month)) {
                    continue;
                }
                OvertimeBalance ob = OvertimeBalance.builder()
                        .user(user)
                        .bizplayId(user.getBizplayId())
                        .jobType(jobType)
                        .year(year)
                        .month(month)
                        .monthlyLimitHours(limit)
                        .createdAt(now)
                        .updatedAt(now)
                        .build();
                overtimeBalanceRepository.save(ob);
                created++;
            }
        }

        String orgInfo = organizationId != null ? " org=" + organizationId : "";
        log.info(
                "Initialized overtime_balance for year {} month {}..{}{}: {} records created for {} users",
                year, startMonth, endMonth, orgInfo, created, users.size()
        );
        return created;
    }

    /**
     * Update a user's job type by bizplayId. Optionally updates monthly_limit_hours for future
     * overtime_balance rows for that user (current year, months >= current month).
     * Verifies that the user belongs to the logged-in admin's organization.
     */
    @Transactional
    public User updateJobType(String bizplayId, UpdateJobTypeRequest request) {
        User user = currentCompany.ownUserByLoginId(bizplayId)
                .orElseThrow(() -> new NotFoundExceptionClass("User not found for bizplayId: " + bizplayId));
        verifyUserBelongsToAdminOrganization(user);
        JobType newJobType = request.getJobType();
        if (newJobType == null) {
            throw new IllegalArgumentException("jobType is required");
        }
        user.setJobType(newJobType);
        user = userRepository.save(user);

        int currentYear = LocalDate.now().getYear();
        int currentMonth = LocalDate.now().getMonthValue();
        List<OvertimeBalance> balances = overtimeBalanceRepository.findByUserAndYear(user, currentYear);
        double newLimit = getMonthlyLimitHours(newJobType);
        for (OvertimeBalance ob : balances) {
            if (ob.getMonth() >= currentMonth) {
                ob.setMonthlyLimitHours(newLimit);
                ob.setJobType(newJobType);
                ob.setUpdatedAt(LocalDateTime.now());
                overtimeBalanceRepository.save(ob);
            }
        }
        log.info("Updated job type to {} for user bizplayId={}", newJobType, bizplayId);
        return user;
    }

    /**
     * Update overtime balance for an employee by bizplayId, month, and year.
     * Only provided fields in the request will be updated.
     * If the balance record doesn't exist, it will be created.
     * Verifies that the user belongs to the logged-in admin's organization.
     */
    @Transactional
    public OvertimeBalanceResponseDto updateOvertimeBalance(String bizplayId, UpdateOvertimeBalanceRequest request) {
        if (request.getMonth() == null || request.getYear() == null) {
            throw new IllegalArgumentException("month and year are required");
        }
        if (request.getMonth() < 1 || request.getMonth() > 12) {
            throw new IllegalArgumentException("month must be between 1 and 12");
        }

        User user = currentCompany.ownUserByLoginId(bizplayId)
                .orElseThrow(() -> new NotFoundExceptionClass("User not found for bizplayId: " + bizplayId));
        verifyUserBelongsToAdminOrganization(user);

        int year = request.getYear();
        int month = request.getMonth();
        LocalDateTime now = LocalDateTime.now();

        Optional<OvertimeBalance> opt = overtimeBalanceRepository.findByUserAndYearAndMonth(user, year, month);
        OvertimeBalance ob;

        if (opt.isPresent()) {
            ob = opt.get();
            // Update only monthlyLimitHours if provided
            if (request.getMonthlyLimitHours() != null) {
                ob.setMonthlyLimitHours(request.getMonthlyLimitHours());
            }
            ob.setUpdatedAt(now);
        } else {
            // Create new record if it doesn't exist
            JobType jobType = user.getJobType() != null ? user.getJobType() : JobType.SW;
            double limit = request.getMonthlyLimitHours() != null 
                    ? request.getMonthlyLimitHours() 
                    : getMonthlyLimitHours(jobType);
            
            ob = OvertimeBalance.builder()
                    .user(user)
                    .bizplayId(user.getBizplayId())
                    .jobType(jobType)
                    .year(year)
                    .month(month)
                    .monthlyLimitHours(limit)
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
        }

        ob = overtimeBalanceRepository.save(ob);
        log.info("Updated overtime balance for user bizplayId={}, year={}, month={}", bizplayId, year, month);
        // Return calculated response (hoursUsed and sessionCount are always calculated from overtime requests)
        return getOvertimeBalanceByUserAndMonthYear(user, month, year);
    }

    /**
     * Find overtime balance for user and month/year (for SummaryService). Returns empty if no row.
     */
    public Optional<OvertimeBalance> findByUserAndYearAndMonth(User user, int year, int month) {
        return overtimeBalanceRepository.findByUserAndYearAndMonth(user, year, month);
    }

    /**
     * Ensure overtime balance record exists for the user/month.
     * Called when an overtime request is finalized as ACCEPTED.
     * Note: hoursUsed and sessionCount are calculated dynamically from overtime requests, not stored.
     */
    @Transactional
    public void addApprovedOvertime(User user, LocalDate overtimeDate, LocalTime startTime, LocalTime endTime) {
        int year = overtimeDate.getYear();
        int month = overtimeDate.getMonthValue();
        Optional<OvertimeBalance> opt = overtimeBalanceRepository.findByUserAndYearAndMonth(user, year, month);
        
        // Only create balance record if it doesn't exist (to store monthly limit)
        if (opt.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            JobType jobType = user.getJobType() != null ? user.getJobType() : JobType.SW;
            double limit = getMonthlyLimitHours(jobType);
            OvertimeBalance ob = OvertimeBalance.builder()
                    .user(user)
                    .bizplayId(user.getBizplayId())
                    .jobType(jobType)
                    .year(year)
                    .month(month)
                    .monthlyLimitHours(limit)
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            overtimeBalanceRepository.save(ob);
        }
    }

    /**
     * Get all users with overtime balance for a specific month and year.
     * Returns overtime balance for all users in the logged-in admin's organization that have balance records.
     * Users without balance records for the specified month/year are excluded.
     */
    public List<OvertimeBalanceResponseDto> getAllUsersOvertimeBalanceByMonthYear(int month, int year) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();
        
        // Get all users from the organization
        List<User> users = userRepository.findByOrganization(organization);
        
        // Get overtime balance for each user, filter out null results (users without balance records)
        return users.stream()
                .map(user -> getOvertimeBalanceByUserAndMonthYear(user, month, year))
                .filter(balance -> balance != null)
                .collect(Collectors.toList());
    }

    /**
     * Get year summary showing overtime balance totals per user.
     * Returns list of users with their total hours and sessions for the year.
     * Only includes users that have overtime data.
     */
    public OvertimeBalanceYearSummarySimpleDto getOvertimeBalanceYearSummary(int year) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();
        
        // Get all users from the organization
        List<User> users = userRepository.findByOrganization(organization);
        
        List<OvertimeBalanceUserSummaryDto> userSummaries = new ArrayList<>();
        
        // Calculate statistics for each user
        for (User user : users) {
            double userTotalHours = 0.0;
            int userTotalSessions = 0;
            
            // Check each month for this user
            for (int month = 1; month <= 12; month++) {
                YearMonth yearMonth = YearMonth.of(year, month);
                LocalDate firstDayOfMonth = yearMonth.atDay(1);
                LocalDate lastDayOfMonth = yearMonth.atEndOfMonth();
                
                int sessionCount = overTimeRequestRepository.countOTApprovedStatus(user.getId(), firstDayOfMonth, lastDayOfMonth);
                Integer totalMinutes = overTimeRequestRepository.countOTApprovedDuration(user.getId(), firstDayOfMonth, lastDayOfMonth);
                
                if (totalMinutes != null && totalMinutes > 0) {
                    userTotalHours += totalMinutes / 60.0;
                }
                userTotalSessions += sessionCount;
            }
            
            // Only add user if they have data
            if (userTotalSessions > 0 || userTotalHours > 0) {
                userSummaries.add(OvertimeBalanceUserSummaryDto.builder()
                        .bizplayId(user.getBizplayId())
                        .userCount(1)
                        .totalHoursUsed(userTotalHours)
                        .totalSessions(userTotalSessions)
                        .build());
            }
        }
        
        return OvertimeBalanceYearSummarySimpleDto.builder()
                .year(year)
                .users(userSummaries)
                .build();
    }

    /**
     * Get overtime balance for a user by bizplayId for all months in a given year.
     * Returns list of overtime balance only for months that have balance records.
     * Verifies that the user belongs to the logged-in admin's organization.
     */
    public List<OvertimeBalanceResponseDto> getUserOvertimeBalanceByYear(String bizplayId, int year) {
        User user = currentCompany.ownUserByLoginId(bizplayId)
                .orElseThrow(() -> new NotFoundExceptionClass("User not found for bizplayId: " + bizplayId));
        verifyUserBelongsToAdminOrganization(user);
        
        // Get overtime balance only for months with balance records
        List<OvertimeBalanceResponseDto> balances = new java.util.ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            OvertimeBalanceResponseDto balance = getOvertimeBalanceByUserAndMonthYear(user, month, year);
            
            // Only add month if balance record exists (not null)
            if (balance != null) {
                balances.add(balance);
            }
        }
        
        return balances;
    }

}
