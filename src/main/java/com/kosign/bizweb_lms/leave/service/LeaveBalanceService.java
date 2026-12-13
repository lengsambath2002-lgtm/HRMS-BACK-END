package com.kosign.bizweb_lms.leave.service;

import com.kosign.bizweb_lms.attendance.model.AttException;
import com.kosign.bizweb_lms.attendance.model.Attendance;
import com.kosign.bizweb_lms.attendance.repository.AttExceptionRepository;
import com.kosign.bizweb_lms.attendance.repository.AttendanceRepository;
import com.kosign.bizweb_lms.auth.model.Auth;
import com.kosign.bizweb_lms.auth.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.employee.model.Contract;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ContractRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.model.LeaveBalance;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.leave.dto.SubordinateLeaveBalance;
import com.kosign.bizweb_lms.leave.dto.UpdateLeaveBalanceRequest;
import com.kosign.bizweb_lms.employee.dto.UserUpdateInfoDTO;
import com.kosign.bizweb_lms.common.exception.ForbiddenException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.attendance.model.AttendanceExceptionRequest;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import com.kosign.bizweb_lms.employee.service.ManageUserSevice;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.auth.model.AuthAccount;
import com.kosign.bizweb_lms.common.tenant.CompanySettings;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.kosign.bizweb_lms.common.util.DateUtils;
import com.kosign.bizweb_lms.org.service.FindLevelManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;

import java.sql.Date;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveBalanceService {
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final UserService userService;
    private final LeaveQueryService leaveQueryService;
    private final UserRepository userRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final ManageUserSevice manageUserSevice;
    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final ContractRepository contractRepository;
    private final AttExceptionRepository attExceptionRepository;
    private final FindLevelManager findLevelManager;
    private final AttendanceRepository attendanceRepository;
    private final com.kosign.bizweb_lms.attendance.service.AttendancePenaltyService attendancePenaltyService;
    private final CurrentCompany currentCompany;
    private final CompanySettings companySettings;
    private final AuthAccountRepository authAccountRepository;

    /** True when the signed-in account is a platform super-admin (same check as LocalAuthService). */
    private boolean isPlatformAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Auth auth)) {
            return false;
        }
        return authAccountRepository.findByUserIdAndOrgId(auth.getUserId(), currentCompany.id())
                .map(AuthAccount::isPlatformAdmin)
                .orElse(false);
    }

    public List<LeaveBalance> getLeaveBalances() {
        User user = userService.getLoggedInUser();
        return leaveBalanceRepository.findByUserAndYear(user, DateUtils.getCurrentYear());
    }

    public List<LeaveBalance> getLeaveBalances(int year) {
        User user = userService.getLoggedInUser();
        return leaveBalanceRepository.findByUserAndYear(user, year);
    }

    /**
     * Generate leave balances for a period: days can be used from the start date until the expiry date and expire
     * after it. The period lies within one calendar year (balances and used days are counted per year).
     */
    @org.springframework.transaction.annotation.Transactional
    public int initialLeaveBalancePeriod(LocalDate from, LocalDate until) {
        if (from == null || until == null) throw new IllegalArgumentException("Choose both a start date and an expiry date.");
        if (until.isBefore(from)) throw new IllegalArgumentException("The expiry date must be on or after the start date.");
        if (until.getYear() != from.getYear())
            throw new IllegalArgumentException("Start and expiry must be in the same year (balances are counted per year).");
        int year = from.getYear();
        initialLeaveBalance(year);
        List<LeaveBalance> all = leaveBalanceRepository.findByYearAndUser_Organization_Id(year, currentCompany.id());
        all.forEach(b -> {
            b.setValidFrom(from);
            b.setValidUntil(until);
        });
        leaveBalanceRepository.saveAll(all);
        return all.size();
    }

    /** The period of a company's balances for a year (first dated balance), if HR generated one. */
    public java.util.Optional<LeaveBalance> periodOf(String orgId, int year) {
        return leaveBalanceRepository.findFirstByYearAndUser_Organization_IdAndValidUntilNotNull(year, orgId);
    }

    public void initialLeaveBalance(int year) {
        // Only the signed-in user's company: its employees and the leave types it offers
        String orgId = currentCompany.id();
        List<User> users = currentCompany.ownUsers();
        List<LeaveType> leaveTypes = companySettings.leaveTypesFor(orgId);

        for (User user : users) {
            // Determine work type (PART_TIME or FULL_TIME)
            WorkType workType = getUserWorkType(user);
            
            for (LeaveType leaveType : leaveTypes) {
                LeaveBalance existingBalance = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, year).orElse(null);
                
                if (existingBalance == null) {
                    Double balanceDay = calculateLeaveBalance(user, leaveType, year, workType);
                    
                    LeaveBalance newBalance = LeaveBalance.builder()
                            .user(user)
                            .leaveType(leaveType)
                            .balanceDay(balanceDay)
                            .year(year)
                            .build();
                    
                    leaveBalanceRepository.save(newBalance);
                } else {
                    // Update existing balance for ANNUAL_LEAVE if user was hired during the year
                    // This ensures prorated leave is calculated correctly for mid-year hires
                    if ("ANNUAL_LEAVE".equalsIgnoreCase(leaveType.getId()) && user.getHiredDate() != null) {
                        LocalDate yearStart = LocalDate.of(year, 1, 1);
                        LocalDate yearEnd = LocalDate.of(year, 12, 31);
                        LocalDate hiredDate = user.getHiredDate();
                        
                        // If hired during the year, recalculate to ensure prorated leave is correct
                        if (!hiredDate.isBefore(yearStart) && !hiredDate.isAfter(yearEnd)) {
                            Double recalculatedBalance = calculateLeaveBalance(user, leaveType, year, workType);
                            if (!existingBalance.getBalanceDay().equals(recalculatedBalance)) {
                                existingBalance.setBalanceDay(recalculatedBalance);
                                leaveBalanceRepository.save(existingBalance);
                            }
                        }
                    }
                    // Update existing balance for MATERNITY_LEAVE and WORK_RELATED_LEAVE to ensure they match default (0.0)
                    else if ("MATERNITY_LEAVE".equalsIgnoreCase(leaveType.getId()) || 
                             "WORK_RELATED_LEAVE".equalsIgnoreCase(leaveType.getId())) {
                        Double expectedBalance = companySettings.defaultDays(orgId, leaveType);
                        if (!existingBalance.getBalanceDay().equals(expectedBalance)) {
                            existingBalance.setBalanceDay(expectedBalance);
                            leaveBalanceRepository.save(existingBalance);
                        }
                    }
                }
            }
        }
    }
    
    /**
     * Gets the work type (PART_TIME or FULL_TIME) for a user
     */
    private WorkType getUserWorkType(User user) {
        if (user.getDefault_work_hour() != null && 
            user.getDefault_work_hour().getWorkHourSet() != null) {
            return user.getDefault_work_hour().getWorkHourSet().getWorkType();
        }
        // Default to FULL_TIME if work type cannot be determined
        return WorkType.FULL_TIME;
    }
    
    /**
     * Calculates leave balance based on employee type, service years, and prorated leave
     */
    private Double calculateLeaveBalance(User user, LeaveType leaveType, int year, WorkType workType) {
        // Only apply special rules to ANNUAL_LEAVE
        String orgId = CompanySettings.orgOf(user);
        if (!"ANNUAL_LEAVE".equalsIgnoreCase(leaveType.getId())) {
            return companySettings.defaultDays(orgId, leaveType);
        }
        
        // Part-Time Employees: Fixed 12 days per year, no prorated leave
        if (workType == WorkType.PART_TIME) {
            return 12.0;
        }
        
        // Full-Time Employees
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        LocalDate hiredDate = user.getHiredDate();
        
        // If hired during the year, calculate prorated leave only (don't add to base)
        if (hiredDate != null && !hiredDate.isBefore(yearStart) && !hiredDate.isAfter(yearEnd)) {
            // Employee hired mid-year: return prorated leave only
            Double proratedLeave = calculateProratedLeave(user, year);
            return proratedLeave;
        }
        
        // If hired before the year starts, calculate full balance with service increments
        Double baseBalance = companySettings.defaultDays(orgId, leaveType);
        
        // Calculate years of service
        int yearsOfService = calculateYearsOfService(user, year);
        
        // Add service-based increments
        if (yearsOfService >= 7) {
            baseBalance += 2.0; // +2 days after 7+ years
        } else if (yearsOfService >= 3) {
            baseBalance += 1.0; // +1 day after 3+ years
        }
        
        return baseBalance;
    }
    
    /**
     * Calculates years of service based on hired date
     */
    private int calculateYearsOfService(User user, int   year) {
        if (user.getHiredDate() == null) {
            return 0;
        }
        
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate hiredDate = user.getHiredDate();
        
        // If hired in the same year, return 0 years
        if (hiredDate.getYear() >= year) {
            return 0;
        }
        
        // Calculate years from hired date to the start of the target year
        return year - hiredDate.getYear();
    }
    
    /**
     * Calculates prorated leave for employees hired mid-year
     * Only applies to FULL_TIME employees
     */
    private Double calculateProratedLeave(User user, int year) {
        if (user.getHiredDate() == null) {
            return 0.0;
        }
        
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        LocalDate hiredDate = user.getHiredDate();
        
        // Only calculate prorated leave if hired during the year
        if (hiredDate.isBefore(yearStart) || hiredDate.isAfter(yearEnd)) {
            return 0.0;
        }
        
        // Calculate prorated leave for each month from hire date to end of year
        double totalProratedLeave = 0.0;
        LocalDate currentMonth = hiredDate.withDayOfMonth(1);
        
        while (!currentMonth.isAfter(yearEnd)) {
            LocalDate monthStart = currentMonth;
            LocalDate monthEnd = currentMonth.withDayOfMonth(currentMonth.lengthOfMonth());
            
            // Adjust for first month (start from hire date)
            if (monthStart.getMonth() == hiredDate.getMonth() && monthStart.getYear() == hiredDate.getYear()) {
                monthStart = hiredDate;
            }
            
            // Adjust for last month (end at year end)
            if (monthEnd.getYear() > year) {
                monthEnd = yearEnd;
            }
            
            // Count working days in the month
            int daysWorked = countWorkingDaysInMonth(user, monthStart, monthEnd);
            
            // Calculate prorated leave for this month
            Double monthlyLeave = calculateMonthlyProratedLeave(daysWorked);
            totalProratedLeave += monthlyLeave;
            
            // Move to next month
            currentMonth = currentMonth.plusMonths(1);
        }
        
        return totalProratedLeave;
    }
    
    /**
     * Counts working days (days with attendance scans) for a user in a date range
     */
    private int countWorkingDaysInMonth(User user, LocalDate startDate, LocalDate endDate) {
        List<Attendance> attendances = attendanceRepository.findByUserAndDateBetween(user, startDate, endDate);
        
        int workingDays = 0;
        for (Attendance attendance : attendances) {
            // Count as working day if there are scans (check-in/check-out)
            if (attendance.getScans() != null && !attendance.getScans().isEmpty()) {
                workingDays++;
            }
        }
        
        return workingDays;
    }
    
    /**
     * Calculates prorated leave for a month based on days worked
     * - 21+ days worked = 1.5 days leave
     * - 16-20 days worked = 1 day leave
     * - Less than 16 days = 0 days leave
     */
    private Double calculateMonthlyProratedLeave(int daysWorked) {
        if (daysWorked >= 21) {
            return 1.5;
        } else if (daysWorked >= 16) {
            return 1.0;
        } else {
            return 0.0;
        }
    }



    public void assignLeaveBalanceToUser(Long userId, Map<String, Double> leaveTypeBalances) {
        User user = currentCompany.ownUser(userId);

        for (Map.Entry<String, Double> entry : leaveTypeBalances.entrySet()) {
            String leaveTypeId = entry.getKey();
            Double balanceValue = entry.getValue();

            LeaveType leaveType = leaveTypeRepository.findById(leaveTypeId)
                    .orElseThrow(() -> new IllegalArgumentException("LeaveType not found for ID: " + leaveTypeId));

            LeaveBalance leaveBalance = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, DateUtils.getCurrentYear())
                    .orElse(null);

            if (leaveBalance == null) {
                leaveBalance = new LeaveBalance();
                leaveBalance.setUser(user);
                leaveBalance.setLeaveType(leaveType);
                leaveBalance.setYear(DateUtils.getCurrentYear());
            }

            leaveBalance.setBalanceDay(balanceValue);
            leaveBalanceRepository.save(leaveBalance);
        }
    }

    /**
     * Update leave balance for a user for a specific year
     * @param userId The ID of the user
     * @param leaveTypeBalances Map of leave type IDs to balance days
     * @param year The year for which to update the leave balance (if null, uses current year)
     * @return Updated leave balance information for the user
     */
    public Map<String, Object> updateLeaveBalanceForUser(Long userId, Map<String, Double> leaveTypeBalances, Integer year) {
        User user = currentCompany.ownUser(userId);

        int targetYear = (year != null) ? year : DateUtils.getCurrentYear();

        // Get the leave types the company offers, for better error messages
        List<LeaveType> allLeaveTypes = companySettings.leaveTypesFor(currentCompany.id());
        List<String> validLeaveTypeIds = allLeaveTypes.stream()
                .map(LeaveType::getId)
                .toList();

        for (Map.Entry<String, Double> entry : leaveTypeBalances.entrySet()) {
            String leaveTypeId = entry.getKey();
            Double balanceValue = entry.getValue();

            if (balanceValue == null || balanceValue < 0) {
                throw new IllegalArgumentException("Leave balance cannot be null or negative for leave type: " + leaveTypeId);
            }

            // Check if leave type exists, provide helpful error message with valid types
            if (!validLeaveTypeIds.contains(leaveTypeId)) {
                throw new IllegalArgumentException(
                    "Invalid leave type ID: '" + leaveTypeId + "'. " +
                    "Valid leave type IDs are: " + String.join(", ", validLeaveTypeIds) + ". " +
                    "You can get all available leave types from GET /leave/leave_types endpoint."
                );
            }

            LeaveType leaveType = leaveTypeRepository.findById(leaveTypeId)
                    .orElseThrow(() -> new IllegalArgumentException("LeaveType not found for ID: " + leaveTypeId));

            LeaveBalance leaveBalance = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, targetYear)
                    .orElse(null);

            if (leaveBalance == null) {
                leaveBalance = LeaveBalance.builder()
                        .user(user)
                        .leaveType(leaveType)
                        .year(targetYear)
                        .balanceDay(balanceValue)
                        .build();
            } else {
                leaveBalance.setBalanceDay(balanceValue);
            }

            leaveBalanceRepository.save(leaveBalance);
        }

        // Return updated leave balance information
        return getLeaveBalancesByUser(userId);
    }

    public List<Map<String, Object>> getAllLeaveBalances() {
        List<User> users = currentCompany.ownUsers();
        List<Map<String, Object>> userLeaveData = new ArrayList<>();

        for (User user : users) {
            List<LeaveBalance> leaveBalances = leaveBalanceRepository.findByUser(user);

            Map<String, Double> leaveTypeAvailableMap = new HashMap<>();
            leaveTypeAvailableMap.put("annual_leave_available", 0.0);
            leaveTypeAvailableMap.put("sick_leave_available", 0.0);
            leaveTypeAvailableMap.put("special_leave_available", 0.0);
            leaveTypeAvailableMap.put("work_related_leave_available", 0.0);
            leaveTypeAvailableMap.put("maternity_leave_available", 0.0);

            for (LeaveBalance leaveBalance : leaveBalances) {
                String leaveTypeId = leaveBalance.getLeaveType().getId().toLowerCase();
                Double balance = leaveBalance.getBalanceDay();

                switch (leaveTypeId) {
                    case "annual_leave":
                        leaveTypeAvailableMap.put("annual_leave_available", balance);
                        break;
                    case "sick_leave":
                        leaveTypeAvailableMap.put("sick_leave_available", balance);
                        break;
                    case "special_leave":
                        leaveTypeAvailableMap.put("special_leave_available", balance);
                        break;
                    case "work_related_leave":
                        leaveTypeAvailableMap.put("work_related_leave_available", balance);
                        break;
                    case "maternity_leave":
                        leaveTypeAvailableMap.put("maternity_leave_available", balance);
                        break;
                }
            }

            Map<String, Object> userData = new HashMap<>();
            userData.put("id", user.getId());
            userData.put("user", user);
            userData.put("leaveType", leaveTypeAvailableMap);

            userLeaveData.add(userData);
        }

        return userLeaveData;
    }


    public Map<String, Object> getLeaveBalancesByUser(Long userId) {
        User user = currentCompany.ownUser(userId);

        int year = DateUtils.getCurrentYear();

        List<LeaveBalance> leaveBalances = leaveBalanceRepository.findByUserAndYear(user, year);

        // Use buildManagerHierarchy to get all managers recursively
        List<ManagerDto> managerDtos = findLevelManager.getAllManagers(user);

        Map<String, Double> leaveTypeAvailableMap = new HashMap<>();

        leaveTypeAvailableMap.put("annual_leave_available", 0.0);
        leaveTypeAvailableMap.put("sick_leave_available", 0.0);
        leaveTypeAvailableMap.put("special_leave_available", 0.0);
        leaveTypeAvailableMap.put("work_related_leave_available", 0.0);
        leaveTypeAvailableMap.put("maternity_leave_available", 0.0);

        for (LeaveBalance leaveBalance : leaveBalances) {
            String leaveTypeId = leaveBalance.getLeaveType().getId().toLowerCase();
            Double balance = leaveBalance.getBalanceDay();

            switch (leaveTypeId) {
                case "annual_leave":
                    leaveTypeAvailableMap.put("annual_leave_available", balance);
                    break;
                case "sick_leave":
                    leaveTypeAvailableMap.put("sick_leave_available", balance);
                    break;
                case "special_leave":
                    leaveTypeAvailableMap.put("special_leave_available", balance);
                    break;
                case "work_related_leave":
                    leaveTypeAvailableMap.put("work_related_leave_available", balance);
                    break;
                case "maternity_leave":
                    leaveTypeAvailableMap.put("maternity_leave_available", balance);
                    break;
                default: break;
            }
        }

        // Return the response map without the unnecessary 'payload' wrapping
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", user.getId());
        response.put("user", user);
        response.put("leaveType", leaveTypeAvailableMap);
        response.put("managers", managerDtos);   // Add managers to the response

        return response;
    }

    public Map<String, Object> getLeaveStatus() {
        return getLeaveStatus(DateUtils.getCurrentYear());
    }

    public Map<String, Object> getLeaveStatus(int year) {
        List<LeaveBalance> leaveBalances = getLeaveBalances(year);
        Map<String, Object> response = new HashMap<>();
        Map<String, Double> leaveCounts = leaveQueryService.getCountOfLeavesByLeaveType(year);
        
        // Get base balances (entitlement - original balance)
        Double annualLeaveBalance = 0.0;
        Double specialLeaveBalance = 0.0;
        Double annualLeaveTaken = leaveCounts.getOrDefault("annual_leave", 0.0);
        Double specialLeaveTaken = leaveCounts.getOrDefault("special_leave", 0.0);
        
        // Store entitlement values for all leave types
        Map<String, Double> entitlements = new HashMap<>();
        
        for (LeaveBalance leaveBalance : leaveBalances) {
            String leaveType = leaveBalance.getLeaveType().getId().toLowerCase();
            // Store entitlement (original balance) for each leave type
            entitlements.put(leaveType, leaveBalance.getBalanceDay());
            
            if ("annual_leave".equals(leaveType)) {
                annualLeaveBalance = leaveBalance.getBalanceDay();
            } else if ("special_leave".equals(leaveType)) {
                specialLeaveBalance = leaveBalance.getBalanceDay();
            }
        }
        
        // Special leave: deduct from AL first, then from Special Leave
        // Calculate remaining annual leave after deducting annual leaves taken
        double remainingAnnualLeave = annualLeaveBalance - annualLeaveTaken;
        
        // Deduct special leave from remaining annual leave first
        Double specialLeaveDeductedFromAL = 0.0;
        Double specialLeaveDeductedFromSpecial = 0.0;
        
        // Always deduct special leave from annual leave first if there's remaining annual leave
        if (specialLeaveTaken > 0 && remainingAnnualLeave > 0) {
            if (specialLeaveTaken <= remainingAnnualLeave) {
                // All special leave can be deducted from annual leave
                specialLeaveDeductedFromAL = specialLeaveTaken;
                remainingAnnualLeave -= specialLeaveTaken;
            } else {
                // Part of special leave deducted from annual leave, rest from special leave
                specialLeaveDeductedFromAL = remainingAnnualLeave;
                specialLeaveDeductedFromSpecial = specialLeaveTaken - remainingAnnualLeave;
                remainingAnnualLeave = 0.0;
            }
        } else if (specialLeaveTaken > 0) {
            // No remaining annual leave, deduct all from special leave
            specialLeaveDeductedFromSpecial = specialLeaveTaken;
        }
        
        // Days the company takes off annual leave for late / missed check-ins (only when its rules say "deduct")
        double attendanceDeduction = ownAttendanceDeduction(leaveBalances, year);
        remainingAnnualLeave -= attendanceDeduction;
        response.put("annual_leave_attendance_deduction", attendanceDeduction);

        // Calculate final available balances
        Double finalAnnualLeaveAvailable = Math.max(0.0, remainingAnnualLeave);
        Double finalSpecialLeaveAvailable = Math.max(0.0, specialLeaveBalance - specialLeaveDeductedFromSpecial);
        
        // Build response with all leave types including entitlement
        for (LeaveBalance leaveBalance : leaveBalances) {
            String leaveType = leaveBalance.getLeaveType().getId().toLowerCase();
            Double entitlement = entitlements.getOrDefault(leaveType, 0.0);
            
            // Add entitlement for all leave types
            response.put(leaveType + "_entitlement", entitlement);
            
            if ("annual_leave".equals(leaveType)) {
                response.put(leaveType + "_available", finalAnnualLeaveAvailable);
                // Annual leave taken includes both actual annual leaves and special leaves deducted from AL
                response.put(leaveType + "_taken", annualLeaveTaken + specialLeaveDeductedFromAL);
            } else if ("special_leave".equals(leaveType)) {
                response.put(leaveType + "_available", finalSpecialLeaveAvailable);
                // Special leave taken shows 0.0 when deducted from annual leave, only shows taken when deducted from special leave balance
                // The actual special leave taken is reflected in annual leave taken instead
                response.put(leaveType + "_taken", specialLeaveDeductedFromSpecial);
            } else {
                // Other leave types (sick, maternity, work_related): available = entitlement - taken
                Double taken = leaveCounts.getOrDefault(leaveType, 0.0);
                response.put(leaveType + "_taken", taken);
                response.put(leaveType + "_available", Math.max(0.0, entitlement - taken));
            }
        }
        
        return response;
    }


    public void initializeLeaveTypes() {
        // The leave type table is shared by all companies: only platform admins may rewrite it.
        if (!isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only a platform admin can initialize leave types.");
        }
        List<LeaveType> leaveTypes = Arrays.asList(new LeaveType("ANNUAL_LEAVE", "Annual Leave", 18.0,
                        "Annual leave"),
                new LeaveType("SICK_LEAVE", "Sick Leave", 7.0,
                        "Sick leave (Sick 3 days up with a certificate from the hospital)"),
                new LeaveType("SPECIAL_LEAVE", "Special Leave", 7.0,
                        "Special leave: deduct from AL first (Married, wife gives birth, immediate family passed away)"),
                new LeaveType("MATERNITY_LEAVE", "Maternity Leave", 0.0, "90 days, given when needed (not a yearly balance)"),
                new LeaveType("WORK_RELATED_LEAVE", "Work Related Leave",0.0, "")
        );

        leaveTypes.forEach(leaveType -> {
            LeaveType existingLeaveType = leaveTypeRepository.findById(leaveType.getId()).orElse(null);
            if (existingLeaveType == null) {
                leaveTypeRepository.save(leaveType);
            } else {
                existingLeaveType.setName(leaveType.getName());
                existingLeaveType.setDescription(leaveType.getDescription());
                existingLeaveType.setDefaultBalanceDay(leaveType.getDefaultBalanceDay());
                leaveTypeRepository.save(existingLeaveType);
            }
        });
    }

    /**
     * This return list of subordinates including their leave balance.
     * There are 2 types of user that can view their subordinates: HR and Manager
     * [{
     *       "userId": 1,
     *       "subordinateName": "박석환",
     *       "position": "",
     *       "leaveBalanceSummary": [
     *         {
     *           "leave_type_id": "ANNUAL_LEAVE",
     *           "entitle": 18,
     *           "taken": 0,
     *           "available": 18
     *         },
     *         {
     *           "leave_type_id": "MATERNITY_LEAVE",
     *           "entitle": 90,
     *           "taken": 0,
     *           "available": 90
     *         },
     *         {
     *           "leave_type_id": "SICK_LEAVE",
     *           "entitle": 7,
     *           "taken": 0,
     *           "available": 7
     *         },
     *         {
     *           "leave_type_id": "SPECIAL_LEAVE",
     *           "entitle": 7,
     *           "taken": 0,
     *           "available": 7
     *         },
     *         {
     *           "leave_type_id": "WORK_RELATED_LEAVE",
     *           "entitle": 0,
     *           "taken": 0,
     *           "available": 0
     *         }
     *       ]
     * @param page
     * @param size
     * @param sortDirection
     * @return A list of Subordinates {@link SubordinateLeaveBalance}
     */
    public List<SubordinateLeaveBalance> getAllLeaveBalanceAndSubordinates(
            LocalDate date,
            int page,
            int size,
            String sortDirection,
            String dvsn_CD
    ){
        // check user's role
        User user = userService.getLoggedInUser();

        //sort by user id
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable        = PageRequest.of(page, size, Sort.by(direction, "user_id"));

        List<Object[]> listObj = new ArrayList<>();

        // Case HR: display all departments
        if (user.getRoles().contains(Role.HR_ADMIN)){
            listObj = leaveBalanceRepository.findAllLeaveBalanceDetail(dvsn_CD,user.getId(), date,
                    currentCompany.id(), pageable);
        }
        // Case Manager, display only his/her department
        else if(user.getRoles().contains(Role.MANAGER_ADMIN)){
            listObj = leaveBalanceRepository.findAllLeaveBalanceDetail(
                    user.getDepartment().getDepartmentCode(), user.getId(), date, currentCompany.id(), pageable);
        }
        // Days the company takes off annual leave for late / missed check-ins (only when its rules say "deduct")
        int year = date == null ? DateUtils.getCurrentYear() : date.getYear();
        Map<Long, Double> deductions = listObj.isEmpty() ? Map.of()
                : attendancePenaltyService.deductionsByUser(currentCompany.id(),
                        LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        return convertJsonString(listObj, deductions);
    }

    /** Annual leave days the signed-in employee loses to late / missed check-ins in the balance's period. */
    private double ownAttendanceDeduction(List<LeaveBalance> balances, int year) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) return 0;
        LeaveBalance annual = balances.stream()
                .filter(b -> b.getLeaveType() != null && "annual_leave".equalsIgnoreCase(b.getLeaveType().getId()))
                .findFirst().orElse(null);
        LocalDate from = annual != null && annual.getValidFrom() != null ? annual.getValidFrom() : LocalDate.of(year, 1, 1);
        LocalDate to = annual != null && annual.getValidUntil() != null ? annual.getValidUntil() : LocalDate.of(year, 12, 31);
        return attendancePenaltyService.deduction(me.getOrganization().getId(), me.getLoginId(), from, to);
    }

    private List<SubordinateLeaveBalance> convertJsonString(List<Object[]> objectList, Map<Long, Double> deductions){
        return objectList.stream().map(obj -> {
            SubordinateLeaveBalance subLeaveBalance = new SubordinateLeaveBalance();
            subLeaveBalance.setUserId((Long) obj[0]);
            subLeaveBalance.setSubordinateName(obj[1].toString());
            subLeaveBalance.setInternalId(obj[2] != null ? obj[2].toString() : null);
            subLeaveBalance.setPosition(obj[3].toString());

            Date date = obj[4] == null ? null : (Date) obj[4];
            LocalDate hiredDate = date == null? null : date.toLocalDate();
            subLeaveBalance.setHiredDate(hiredDate);

            // summary leave balance comes in the pair of key value
            String summaryLeaveBalanceStr = (String) obj[5];
            ObjectMapper objectMapper     = new ObjectMapper();
            try {
                List<Map<String, Object>> leaveBalances = objectMapper.readValue(
                        summaryLeaveBalanceStr, new TypeReference<>() {});
                
                // Apply correct calculation logic for annual and special leave
                // Special leave is deducted from annual leave first, then from special leave balance
                Double annualLeaveEntitle = 0.0;
                Double specialLeaveEntitle = 0.0;
                Double annualLeaveTaken = 0.0;
                Double specialLeaveTaken = 0.0;
                
                // Extract values from the leave balances
                for (Map<String, Object> leaveBalance : leaveBalances) {
                    String leaveTypeId = ((String) leaveBalance.get("leave_type_id")).toLowerCase();
                    if ("annual_leave".equals(leaveTypeId)) {
                        annualLeaveEntitle = getDoubleValue(leaveBalance.get("entitle"));
                        annualLeaveTaken = getDoubleValue(leaveBalance.get("taken"));
                    } else if ("special_leave".equals(leaveTypeId)) {
                        specialLeaveEntitle = getDoubleValue(leaveBalance.get("entitle"));
                        specialLeaveTaken = getDoubleValue(leaveBalance.get("taken"));
                    }
                }
                
                // Calculate remaining annual leave after deducting annual leaves taken
                double remainingAnnualLeave = annualLeaveEntitle - annualLeaveTaken;
                
                // Deduct special leave from remaining annual leave first
                Double specialLeaveDeductedFromAL = 0.0;
                Double specialLeaveDeductedFromSpecial = 0.0;
                
                if (specialLeaveTaken > 0) {
                    if (remainingAnnualLeave > 0) {
                        // Deduct special leave from annual leave first
                        if (specialLeaveTaken <= remainingAnnualLeave) {
                            // All special leave can be deducted from annual leave
                            specialLeaveDeductedFromAL = specialLeaveTaken;
                            remainingAnnualLeave -= specialLeaveTaken;
                        } else {
                            // Part of special leave deducted from annual leave, rest from special leave
                            specialLeaveDeductedFromAL = remainingAnnualLeave;
                            specialLeaveDeductedFromSpecial = specialLeaveTaken - remainingAnnualLeave;
                            remainingAnnualLeave = 0.0;
                        }
                    } else {
                        // No remaining annual leave, deduct all from special leave
                        specialLeaveDeductedFromSpecial = specialLeaveTaken;
                    }
                }
                
                // late / missed check-ins, when the company deducts them
                double attendanceDeduction = deductions.getOrDefault(subLeaveBalance.getUserId(), 0.0);
                remainingAnnualLeave -= attendanceDeduction;

                // Calculate final available balances
                Double finalAnnualLeaveAvailable = Math.max(0.0, remainingAnnualLeave);
                Double finalSpecialLeaveAvailable = Math.max(0.0, specialLeaveEntitle - specialLeaveDeductedFromSpecial);
                
                // Update the leave balances with corrected values
                for (Map<String, Object> leaveBalance : leaveBalances) {
                    String leaveTypeId = ((String) leaveBalance.get("leave_type_id")).toLowerCase();
                    
                    if ("annual_leave".equals(leaveTypeId)) {
                        leaveBalance.put("available", finalAnnualLeaveAvailable);
                        // Annual leave taken includes both actual annual leaves and special leaves deducted from AL
                        leaveBalance.put("taken", annualLeaveTaken + specialLeaveDeductedFromAL);
                        leaveBalance.put("attendanceDeduction", attendanceDeduction);
                    } else if ("special_leave".equals(leaveTypeId)) {
                        leaveBalance.put("available", finalSpecialLeaveAvailable);
                        // Special leave taken shows 0.0 when deducted from annual leave, only shows taken when deducted from special leave balance
                        // The actual special leave taken is reflected in annual leave taken instead
                        leaveBalance.put("taken", specialLeaveDeductedFromSpecial);
                    }
                    // Other leave types (sick, maternity, work_related) keep their original values
                }
                
                subLeaveBalance.setLeaveBalanceSummary(leaveBalances);
            } catch (JsonProcessingException e) {
                throw new RuntimeException(e);
            }

            return subLeaveBalance;
        }).collect(Collectors.toList());
    }
    
    /**
     * Helper method to safely convert Object to Double
     */
    private Double getDoubleValue(Object value) {
        if (value == null) {
            return 0.0;
        }
        if (value instanceof Double) {
            return (Double) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException e) {
                return 0.0;
            }
        }
        return 0.0;
    }

    /**
     * Update user information including hired date, annual leave, department, managers,
     * roles, contract, remark and organization
     *
     * @param userId The ID of the user to update
     * @return The updated user data
     */
    @Transactional
    public Map<String, Object> updateUserInformation(Long userId, UserUpdateInfoDTO updateDTO) {

        // Retrieve the user by ID
        User user = currentCompany.ownUser(userId);

        // Apply updates if provided
        updateUserBasicInfo(user, updateDTO);

        // update role
        updateUserRoles(user, updateDTO.getRoles());

        // Update related entities
        updateAnnualLeaveBalance(user, updateDTO.getAnnualLeaveAvailable());

        // Update attendance exceptions
        updateAttendanceExceptions(user, updateDTO.getAttendanceExceptions());


        // Save user changes
        userRepository.save(user);


        // Return the updated user information
        return getUpdatedUserData(userId);
    }

    /**
     * Find user by ID or throw exception
     */
    private User findUserById(Long userId) {
        return currentCompany.ownUser(userId);
    }

    /**
     * Update basic user information from DTO
     */
    private void updateUserBasicInfo(User user, UserUpdateInfoDTO updateDTO) {

        User updateBy = userService.getLoggedInUser();

        user.setUpdatedBy(updateBy);

        user.setUpdatedAt(LocalDate.now());

        // Update hired date
        if (updateDTO.getHiredDate() != null) {
            user.setHiredDate(updateDTO.getHiredDate());
        }

        // Update department
        if (updateDTO.getDepartmentId() != null) {
            // Only a department of the signed-in user's company
            Department department = departmentRepository.findById(updateDTO.getDepartmentId())
                    .filter(d -> d.getOrganization() != null
                            && Objects.equals(d.getOrganization().getId(), currentCompany.id()))
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Department with ID " + updateDTO.getDepartmentId() + " not found"));
            user.setDepartment(department);
        }

        // Update organization: a user/department can never be moved to another company,
        // so any organizationId other than the caller's own company is ignored.
        if (updateDTO.getOrganizationId() != null
                && Objects.equals(updateDTO.getOrganizationId(), currentCompany.id())) {
            updateOrganization(user, updateDTO.getOrganizationId());
        }

        // Update contract (only a contract of the signed-in user's company)
        if (updateDTO.getContractId() != null) {
            Contract contract = contractRepository.findByIdAndOrgId(updateDTO.getContractId(), currentCompany.id())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Contract with ID " + updateDTO.getContractId() + " not found"));
            user.setContract(contract);

        }
        // Update remark
        if (updateDTO.getRemark() != null) {
            user.setRemark(updateDTO.getRemark());
        }

        //update topik
        if (updateDTO.getTopikLevel() != null) {
            user.setTopikLevel(updateDTO.getTopikLevel());
        }else {
            user.setTopikLevel(null);
        }

        // Basic profile (HRMS is the source of truth for these)
        if (updateDTO.getFullName() != null) {
            String fullName = updateDTO.getFullName().trim();
            if (fullName.isEmpty()) {
                throw new IllegalArgumentException("Full name is required.");
            }
            user.setFullName(fullName);
            user.setName(fullName);
        }
        if (updateDTO.getPhone() != null) {
            user.setPhone(updateDTO.getPhone().trim());
        }
        if (updateDTO.getPosition() != null) {
            user.setPosition(updateDTO.getPosition().trim());
        }
        if (updateDTO.getEmail() != null) {
            String email = updateDTO.getEmail().trim();
            if (!email.isEmpty() && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                throw new IllegalArgumentException("Email address is not valid.");
            }
            user.setEmail(email.isEmpty() ? null : email);
            // Sign-in codes and temporary passwords go to the login account's email: keep it in step.
            if (user.getLoginId() != null && user.getOrganization() != null) {
                authAccountRepository.findByUserIdAndOrgId(user.getLoginId(), user.getOrganization().getId())
                        .ifPresent(account -> {
                            account.setEmail(user.getEmail());
                            authAccountRepository.save(account);
                        });
            }
        }

        // update internal
        if (updateDTO.getInternalId() != null) {
            user.setInternalId(updateDTO.getInternalId());
        }

        // update edu
        if (updateDTO.getEdu() != null) {
            user.setEdu(updateDTO.getEdu());
        }

        // update khmer name
        if (updateDTO.getKhmerName() != null) {
            user.setKhmerName(updateDTO.getKhmerName());
        }

        // update korean name
        if (updateDTO.getKoreanName() != null) {
            user.setKoreanName(updateDTO.getKoreanName());
        }

        // update gender
        if (updateDTO.getGender() != null) {
            user.setGender(updateDTO.getGender());
        }

        // update date of birth
        if (updateDTO.getDateOfBirth() != null) {
            user.setDateOfBirth(updateDTO.getDateOfBirth());
        }

        // update work hour
        if (updateDTO.getWorkHour() != null) {
            String startTime=updateDTO.getWorkHour().split("-")[0];
            String endTime=updateDTO.getWorkHour().split("-")[1];
            userRepository.updateWorkHour(user.getId(),startTime,endTime);
        }
    }

    /**
     * Update organization for user and associated department
     */
    private void updateOrganization(User user, String organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Organization with ID " + organizationId + " not found"));

        // Update department's organization (if department exists)
        if (user.getDepartment() != null) {
            user.getDepartment().setOrganization(organization);
        }
    }

    /**
     * Update user roles from string list
     */
    private void updateUserRoles(User user, List<String> roleStrings) {
        if (roleStrings == null || roleStrings.isEmpty()) {
            return;
        }

        Set<Role> roles = new HashSet<>();

        for (String roleString : roleStrings) {
            try {
                Role role = Role.valueOf(roleString.toUpperCase());
                roles.add(role);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid role: " + roleString);
            }
        }

        user.setRoles(roles);
    }

    /**
     * Update annual leave balance if provided
     */
    private void updateAnnualLeaveBalance(User user, Double annualLeaveBalance) {
        if (annualLeaveBalance != null) {
            updateLeaveBalance(user, "ANNUAL_LEAVE", annualLeaveBalance);
        }
    }

    /**
     * Update user managers if provided
     */
    private void updateUserManagers(Long userId, List<Long> managerIds) {
        manageUserSevice.updateSpecificManagersByIndex(userId, managerIds);
    }

    /**
     * Helper method to update a specific leave balance
     */
    private void updateLeaveBalance(User user, String leaveTypeId, Double balanceDay) {
        // Get the current year
        int currentYear = LocalDate.now().getYear();

        // Find leave type
        LeaveType leaveType = leaveTypeRepository.findById(leaveTypeId)
                .orElseThrow(() -> new IllegalArgumentException("Leave type " + leaveTypeId + " not found"));

        // Find the leave balance for this user, leave type, and current year
        LeaveBalance leaveBalance = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, currentYear)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Leave balance for type " + leaveTypeId + " not found for user"));

        leaveBalance.setBalanceDay(balanceDay);
        leaveBalanceRepository.save(leaveBalance);
    }

    /**
     * Helper method to get updated user data after changes
     */
    private Map<String, Object> getUpdatedUserData(Long userId) {
        // Get the base user data including leave balances and managers
        Map<String, Object> response = getLeaveBalancesByUser(userId);

        // Add attendance exceptions to the response
        User user = userRepository.findById(userId).filter(currentCompany::owns).orElse(null);
        if (user != null) {
            List<AttException> attendanceExceptions = attExceptionRepository.findByUser(user);
            response.put("attendanceExceptions", attendanceExceptions);
        }
        return response;
    }

    /**
     * Update attendance exceptions for the user
     * @param user The user to update
     * @param attendanceExceptions List of attendance exception requests
     */
    private void updateAttendanceExceptions(User user, List<AttendanceExceptionRequest> attendanceExceptions) {

        // Clear existing attendance exceptions
        attExceptionRepository.deleteByUserId(user);

        // Process new attendance exceptions
        for (AttendanceExceptionRequest request : attendanceExceptions) {
            // Only create if all required fields are provided and not empty
            if (isValidAttendanceException(request)) {
                AttException attException = new AttException();
                attException.setUser(user);
                attException.setStartDate(request.getStartDate());
                attException.setEndDate(request.getEndDate());
                attException.setReason(request.getReason());

                attExceptionRepository.save(attException);
            }
        }
    }

    /**
     * Validate if attendance exception request has all required fields
     * @param request The attendance exception request to validate
     * @return true if valid, false otherwise
     */
    private boolean isValidAttendanceException(AttendanceExceptionRequest request) {
        return request != null &&
                request.getStartDate() != null &&
                request.getEndDate() != null &&
                request.getReason() != null &&
                !request.getReason().trim().isEmpty();
    }

    /**
     * Update Annual Leave by login_id
     * @param loginId login_id
     * return user info
     */
    public List<Map<String, Object>> updateAnnualLeaveBalance(@PathVariable("login_id") List<String> loginId, Double annualLeaveBalance) {
        List<Map<String, Object>> updatedUserDetails = new ArrayList<>();
        User updateBy = userService.getLoggedInUser();
        for (String loginIdStr : loginId) {
            // Only employees of the signed-in user's company (others are skipped like unknown ids)
            Optional<User> userOpt = currentCompany.ownUserByLoginId(loginIdStr);
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                user.setUpdatedBy(updateBy);
                user.setUpdatedAt(LocalDate.now());
                // Update annual leave balance for the current year
                updateAnnualLeaveBalance(user, annualLeaveBalance);
                
                // Get detailed leave balance information for the updated user
                Map<String, Object> userDetails = getLeaveBalancesByUser(user.getId());
                updatedUserDetails.add(userDetails);
            }
        }
        
        return updatedUserDetails;
    }

    /**
     * Delete leave balance
     */
    public void removeLeaveBalance(int year) throws Exception {
        // Permission (leave.policy) is checked by the controller.
        // Only the balances of the signed-in user's company
        List<LeaveBalance> leaveBalances = leaveBalanceRepository.findByYearAndUser_Organization_Id(year,
                currentCompany.id());
        if (leaveBalances.isEmpty()) {
            throw new NotFoundExceptionClass("Leave balance does not exist");
        }
        leaveBalanceRepository.deleteAll(leaveBalances);
    }
}
