package com.kosign.bizweb_lms.leave.service;

import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.calendar.repository.PublicHolidayRespository;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.dto.LeaveByUserListDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveRequestDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveResponseDTO;
import com.kosign.bizweb_lms.leave.model.Leave;
import com.kosign.bizweb_lms.leave.model.LeaveBalance;
import com.kosign.bizweb_lms.leave.model.LeaveHistory;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveHistoryRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.notification.dto.WebPushNotificationRequest;
import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import com.kosign.bizweb_lms.notification.repository.NotificationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationReceiverRepository;
import com.kosign.bizweb_lms.org.dto.ManagerApproveLineDTO;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;

import com.kosign.bizweb_lms.common.async.ServiceAsync;
import com.kosign.bizweb_lms.leave.controller.LeaveController;
import com.kosign.bizweb_lms.common.exception.ForbiddenException;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.common.exception.NullPointerExceptionClass;
import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.schedule.model.WorkShift;
import com.kosign.bizweb_lms.common.tenant.CompanySettings;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import com.kosign.bizweb_lms.auth.service.EmailService;
import com.kosign.bizweb_lms.notification.service.NotificationService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.storage.StorageService;
import com.kosign.bizweb_lms.common.util.DtoConverter;
import com.kosign.bizweb_lms.org.service.FindLevelManager;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.coyote.BadRequestException;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveService {
    private final LeaveRepository leaveRepository;
    private final UserRepository userRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final UserService userService;
    private final ManageUseRepository manageUseRepository;
    private final EmailService emailService;
    private final FindLevelManager findLevelManager;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;
    private final DepartmentRepository departmentRepository;
    private final LeaveHistoryRepository leaveHistoryRepository;
    private final ServiceAsync serviceAsync;
    private final StorageService storageService;
    private final CurrentCompany currentCompany;
    private final CompanySettings companySettings;
    private final com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository leaveBalanceRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.policy.service.CompanyRuleService> rules;
    // lazy: LeaveBalanceService itself depends on this service
    private final org.springframework.beans.factory.ObjectProvider<LeaveBalanceService> leaveBalanceService;

    private static String days(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    /** Public holidays of one company (holidays are per company). */
    private Set<String> loadHolidayDates(String orgId) {
        if (orgId == null) return new HashSet<>();
        return publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId).stream()
                .map(Public_Holiday::getDate)
                .collect(Collectors.toSet());
    }

    /** Leave with this id if it belongs to the signed-in user's company, else "not found". */
    private Leave ownLeave(Long leaveId) {
        Leave leave = leaveRepository.findById(leaveId)
                .orElseThrow(() -> new NotFoundExceptionClass("Leave id not found"));
        if (!currentCompany.owns(leave.getUser())) {
            throw new NotFoundExceptionClass("Leave id not found");
        }
        return leave;
    }

    /** Department with this id if it belongs to the signed-in user's company, else "not found". */
    private Department ownDepartment(Long departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new NotFoundExceptionClass("department id not found"));
        if (department.getOrganization() == null
                || !Objects.equals(department.getOrganization().getId(), currentCompany.id())) {
            throw new NotFoundExceptionClass("department id not found");
        }
        return department;
    }

    /** Users with these login ids inside one company (login ids are only unique per company). */
    private List<User> usersByLoginIdsInCompany(Collection<String> loginIds, String orgId) {
        return userRepository.findAllByLoginIdIn(new ArrayList<>(loginIds)).stream()
                .filter(u -> u.getOrganization() != null && Objects.equals(u.getOrganization().getId(), orgId))
                .toList();
    }

    private boolean isHoliday(LocalDate date, Set<String> holidayDates) {
        return holidayDates.contains(date.toString());
    }

    private static final Set<String> HR_VERIFIED_LEAVE_TYPES = Set.of(
            "SICK_LEAVE", "SPECIAL_LEAVE", "MATERNITY_LEAVE"
    );

    private boolean isHrVerifiedLeaveType(Leave leave) {
        return leave.getLeaveType() != null
                && HR_VERIFIED_LEAVE_TYPES.contains(leave.getLeaveType().getId());
    }

    public boolean isWeekend(LocalDate date) {
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    private void validateNotWeekendOrHoliday(LocalDate date, String label, Set<String> holidayDates) {
        if (isWeekend(date)) {
            throw new InternalServerErrorException(label + " cannot be on a weekend");
        }
        if (isHoliday(date, holidayDates)) {
            throw new InternalServerErrorException(label + " cannot be on a holiday");
        }
    }

    public double calculateWorkdayFraction(LocalDate startDate, LocalDate endDate, WorkShift startShift,
            WorkShift endShift, Set<String> holidayDates) {
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("The start date should not be after the end date");
        }

        double totalWorkdayFraction = 0.0;

        if (startDate.equals(endDate)) {
            if (!isWeekend(startDate) && !isHoliday(startDate, holidayDates)) {
                if (startShift == endShift) {
                    totalWorkdayFraction += 0.5;
                } else {
                    totalWorkdayFraction += 1.0;
                }
            }
        } else {
            if (!isWeekend(startDate) && !isHoliday(startDate, holidayDates)) {
                totalWorkdayFraction += (startShift.equals(WorkShift.MORNING)) ? 1.0 : 0.5;
            }

            if (!isWeekend(endDate) && !isHoliday(endDate, holidayDates)) {
                totalWorkdayFraction += (endShift.equals(WorkShift.EVENING)) ? 1.0 : 0.5;
            }

            LocalDate currentDate = startDate.plusDays(1);
            while (currentDate.isBefore(endDate)) {
                if (!isWeekend(currentDate) && !isHoliday(currentDate, holidayDates)) {
                    totalWorkdayFraction += 1.0;
                }
                currentDate = currentDate.plusDays(1);
            }
        }

        return totalWorkdayFraction;
    }

    @Transactional
    public void updateLeaveStatus(List<Long> leaveIds, LeaveStatus leaveStatus) {
        User loggedInUser = userService.getLoggedInUser();

        if (!loggedInUser.getRoles().contains(Role.MANAGER_ADMIN) && !loggedInUser.getRoles().contains(Role.HR_ADMIN)) {
            throw new ForbiddenException(
                    "User is not authorized to update leave request status. Only MANAGER_ADMIN or HR_ADMIN can update it.");
        }

        if (leaveStatus == LeaveStatus.REQUEST || leaveStatus == LeaveStatus.CANCELLED) {
            throw new IllegalArgumentException("Managers cannot set status to REQUEST. Use ACCEPTED or REJECTED.");
        }

        // ── Q1-Q3: Eager-fetch leaves + all associations (3 queries, zero lazy loading) ──
        List<Leave> leaves = leaveRepository.findAllByIdWithUserAndLeaveType(leaveIds);
        if (leaves.isEmpty()) {
            throw new NotFoundExceptionClass("Leave not found");
        }
        // Only leaves of the signed-in user's company may be approved/rejected.
        for (Leave l : leaves) {
            currentCompany.requireOwn(l.getUser());
            if (l.getStatus() == LeaveStatus.CANCELLED)
                throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.CONFLICT,
                        "The employee cancelled this request.");
        }
        leaveRepository.initializeApprovers(leaveIds);
        leaveRepository.initializeManagerApprovals(leaveIds);

        // ── Q4: Single batch query for all manager relationships ──
        Set<Long> allUserIds = leaves.stream()
                .map(l -> l.getUser().getId())
                .collect(Collectors.toSet());

        Map<String, ManageUser> managerCache = new HashMap<>();
        for (ManageUser mu : manageUseRepository.findByUserIdIn(allUserIds)) {
            managerCache.put(mu.getUser().getId() + "_" + mu.getManager().getId(), mu);
        }

        // ── Q5: Resolve managed user entity once (not per-leave) ──
        boolean isHrAdmin = loggedInUser.getRoles().contains(Role.HR_ADMIN);
        User managedUser = userRepository.findById(loggedInUser.getId())
                .orElseThrow(() -> new NotFoundExceptionClass("User not found"));

        List<LeaveHistory> historiesToSave = new ArrayList<>();
        Map<Leave, Set<Long>> leaveNotificationMap = new LinkedHashMap<>();

        for (Leave leave : leaves) {

            boolean isAuthorizedApprover = false;
            Integer currentManagerLevel = null;

            // HR_ADMIN can update without being a manager
            if (isHrAdmin) {
                isAuthorizedApprover = true;
            } else {
                // MANAGER_ADMIN must be in approver list and be a manager
                if (leave.getApprover() != null) {
                    for (User approver : leave.getApprover()) {

                        if (!approver.getId().equals(loggedInUser.getId())) {
                            continue;
                        }

                        isAuthorizedApprover = true;

                        String cacheKey = leave.getUser().getId() + "_" + loggedInUser.getId();
                        ManageUser currentManageUser = managerCache.get(cacheKey);
                        if (currentManageUser == null) {
                            throw new ForbiddenException("You are not a manager of this user.");
                        }

                        currentManagerLevel = currentManageUser.getManagerLevel();

                        // Check if this manager has already acted (prevent changing approval/rejection)
                        if (leave.getManagerApprovals() != null && !leave.getManagerApprovals().isEmpty()) {
                            boolean alreadyActed = leave.getManagerApprovals().entrySet().stream()
                                    .anyMatch(entry -> entry.getKey().getId().equals(loggedInUser.getId()));
                            if (alreadyActed) {
                                throw new ForbiddenException(
                                        "You have already approved or rejected this leave request. Cannot change your decision.");
                            }
                        }

                        // Sequential approval: All lower-level managers must approve first
                        if (leave.getManagerApprovals() != null && !leave.getManagerApprovals().isEmpty()) {
                            Long leaveUserId = leave.getUser().getId();

                            Map<Long, Integer> managerLevelCache = new HashMap<>();
                            if (leave.getApprover() != null) {
                                for (User approverUser : leave.getApprover()) {
                                    ManageUser mu = managerCache.get(leaveUserId + "_" + approverUser.getId());
                                    if (mu != null) {
                                        managerLevelCache.put(approverUser.getId(), mu.getManagerLevel());
                                    }
                                }
                            }
                            for (User manager : leave.getManagerApprovals().keySet()) {
                                ManageUser mu = managerCache.get(leaveUserId + "_" + manager.getId());
                                if (mu != null) {
                                    managerLevelCache.put(manager.getId(), mu.getManagerLevel());
                                }
                            }

                            // Check if any lower-level manager has rejected
                            Integer finalCurrentManagerLevel = currentManagerLevel;
                            boolean lowerLevelRejected = leave.getManagerApprovals().entrySet().stream()
                                    .anyMatch(entry -> {
                                        if (entry.getValue() == LeaveStatus.REJECTED) {
                                            Integer rejectingLevel = managerLevelCache.get(entry.getKey().getId());
                                            return rejectingLevel != null && rejectingLevel < finalCurrentManagerLevel;
                                        }
                                        return false;
                                    });

                            if (lowerLevelRejected) {
                                throw new ForbiddenException(
                                        "Cannot approve: A lower-level manager has already rejected this request.");
                            }

                            // Check if ALL managers at each lower level have approved
                            Map<Integer, List<User>> approversByLevel = new HashMap<>();
                            if (leave.getApprover() != null) {
                                for (User approverUser : leave.getApprover()) {
                                    Integer level = managerLevelCache.get(approverUser.getId());
                                    if (level != null) {
                                        approversByLevel.computeIfAbsent(level, k -> new ArrayList<>())
                                                .add(approverUser);
                                    }
                                }
                            }

                            for (int level = 1; level < currentManagerLevel; level++) {
                                final int checkLevel = level;
                                List<User> managersAtLevel = approversByLevel.getOrDefault(checkLevel,
                                        new ArrayList<>());

                                if (managersAtLevel.isEmpty()) {
                                    continue;
                                }

                                long approvedCount = leave.getManagerApprovals().entrySet().stream()
                                        .filter(entry -> {
                                            if (entry.getValue() == LeaveStatus.ACCEPTED) {
                                                Integer approverLevel = managerLevelCache.get(entry.getKey().getId());
                                                return approverLevel != null && approverLevel == checkLevel;
                                            }
                                            return false;
                                        })
                                        .count();

                                boolean levelRejected = leave.getManagerApprovals().entrySet().stream()
                                        .anyMatch(entry -> {
                                            if (entry.getValue() == LeaveStatus.REJECTED) {
                                                Integer approverLevel = managerLevelCache.get(entry.getKey().getId());
                                                return approverLevel != null && approverLevel == checkLevel;
                                            }
                                            return false;
                                        });

                                if (levelRejected) {
                                    throw new ForbiddenException(
                                            "Cannot proceed: A Manager at Level " + checkLevel
                                                    + " has already rejected this request.");
                                }

                                if (approvedCount < managersAtLevel.size()) {
                                    throw new ForbiddenException(
                                            "All Manager Level " + checkLevel
                                                    + " managers must approve or reject before Manager Level "
                                                    + currentManagerLevel + " can act. " +
                                                    "(" + approvedCount + " of " + managersAtLevel.size()
                                                    + " managers at Level " + checkLevel + " have acted)");
                                }
                            }
                        } else {
                            // No manager has acted yet - only Level 1 can act first
                            if (currentManagerLevel != 1) {
                                throw new ForbiddenException(
                                        "Manager Level 1 must approve or reject first.");
                            }
                        }

                        break;
                    }
                }
            }

            if (!isAuthorizedApprover) {
                throw new ForbiddenException(
                        "User is not authorized to update this leave request.");
            }

            Set<Long> approverIds = (leave.getApprover() != null)
                    ? leave.getApprover().stream()
                            .map(User::getId)
                            .collect(Collectors.toSet())
                    : new HashSet<>();

            if (isHrAdmin && !approverIds.contains(loggedInUser.getId())) {
                approverIds.add(loggedInUser.getId());
            }

            if (leave.getManagerApprovals() == null) {
                leave.setManagerApprovals(new HashMap<>());
            }

            LeaveStatus previousStatus = leave.getStatus();

            User existingManagerKey = leave.getManagerApprovals().keySet().stream()
                    .filter(u -> u.getId().equals(loggedInUser.getId()))
                    .findFirst()
                    .orElse(null);

            if (existingManagerKey != null) {
                leave.getManagerApprovals().put(existingManagerKey, leaveStatus);
            } else {
                leave.getManagerApprovals().put(managedUser, leaveStatus);
            }

            // HR_ADMIN action is final - immediately approve or reject
            if (isHrAdmin) {
                if (leaveStatus == LeaveStatus.ACCEPTED) {
                    leave.setStatus(LeaveStatus.ACCEPTED);
                    leave.setApprovedDate(LocalDate.now());
                } else if (leaveStatus == LeaveStatus.REJECTED) {
                    leave.setStatus(LeaveStatus.REJECTED);
                    leave.setRejectedDate(LocalDate.now());
                }
                leave.setUpdatedAt(LocalDateTime.now());
            } else {
                // Sequential manager approval workflow
                Integer highestManagerLevel = null;
                if (leave.getApprover() != null && !leave.getApprover().isEmpty()) {
                    Long leaveUserId = leave.getUser().getId();
                    highestManagerLevel = leave.getApprover().stream()
                            .map(approver -> {
                                ManageUser mu = managerCache.get(leaveUserId + "_" + approver.getId());
                                return mu != null ? mu.getManagerLevel() : null;
                            })
                            .filter(Objects::nonNull)
                            .max(Integer::compareTo)
                            .orElse(null);
                }

                boolean anyApproverRejected = leave.getManagerApprovals().entrySet().stream()
                        .anyMatch(
                                e -> e.getValue() == LeaveStatus.REJECTED && approverIds.contains(e.getKey().getId()));

                boolean needsHrVerification = isHrVerifiedLeaveType(leave);

                if (anyApproverRejected) {
                    leave.setStatus(LeaveStatus.REJECTED);
                    leave.setRejectedDate(LocalDate.now());
                } else if (leaveStatus == LeaveStatus.ACCEPTED && currentManagerLevel != null
                        && highestManagerLevel != null) {
                    if (currentManagerLevel.equals(highestManagerLevel)) {
                        if (needsHrVerification) {
                            leave.setStatus(LeaveStatus.PENDING);
                        } else {
                            leave.setStatus(LeaveStatus.ACCEPTED);
                            leave.setApprovedDate(LocalDate.now());
                        }
                    } else {
                        leave.setStatus(LeaveStatus.PENDING);
                    }
                } else if (leaveStatus == LeaveStatus.REJECTED) {
                    leave.setStatus(LeaveStatus.REJECTED);
                    leave.setRejectedDate(LocalDate.now());
                }

                leave.setUpdatedAt(LocalDateTime.now());
            }

            LeaveHistory leaveHistory = new LeaveHistory();
            leaveHistory.setLeave(leave);
            leaveHistory.setCurrentStatus(leave.getStatus());
            leaveHistory.setPreviousStatus(previousStatus);
            leaveHistory.setPreviousStartDate(leave.getStartDate());
            leaveHistory.setCurrentStartDate(leave.getStartDate());
            leaveHistory.setPreviousEndDate(leave.getEndDate());
            leaveHistory.setCurrentEndDate(leave.getEndDate());
            leaveHistory.setPreviousWorkDayFraction(leave.getWorkDayFraction());
            leaveHistory.setCurrentWorkDayFraction(leave.getWorkDayFraction());
            leaveHistory.setModificationTimestamp(LocalDateTime.now());
            leaveHistory.setModifiedBy(loggedInUser);
            historiesToSave.add(leaveHistory);

            if (leave.getStatus() == LeaveStatus.ACCEPTED || leave.getStatus() == LeaveStatus.REJECTED) {
                leaveNotificationMap.put(leave, new HashSet<>(approverIds));
            }
        }

        // ── Batch persist: 2 queries instead of 2*N ──
        leaveRepository.saveAll(leaves);
        leaveHistoryRepository.saveAll(historiesToSave);

        // ── Notification: batch-fetch tokens once, then send per-leave with correct conditional logic ──
        if (!leaveNotificationMap.isEmpty()) {
            Set<Long> receiverUserIds = leaveNotificationMap.keySet().stream()
                    .map(l -> l.getUser().getId())
                    .collect(Collectors.toSet());
            Map<Long, List<String>> tokensByUserId = new HashMap<>();
            for (NotificationModel nm : notificationRepository.findByUserIdIn(receiverUserIds)) {
                if (nm.getDeviceToken() != null) {
                    tokensByUserId.computeIfAbsent(nm.getUserId(), k -> new ArrayList<>())
                            .add(nm.getDeviceToken());
                }
            }

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy");

            for (Map.Entry<Leave, Set<Long>> notifEntry : leaveNotificationMap.entrySet()) {
                Leave updatedLeave = notifEntry.getKey();
                Set<Long> approverIds = notifEntry.getValue();

                String start = updatedLeave.getStartDate().format(formatter);
                String end = updatedLeave.getEndDate().format(formatter);
                String dateRange = start + " - " + end;

                UserNotification userNotification = new UserNotification();
                userNotification.setType(updatedLeave.getLeaveType().getName());
                if (Objects.equals(updatedLeave.getLeaveType().getId(), "ANNUAL_LEAVE")) {
                    userNotification.setType("ANNUAL_LEAVE");
                    userNotification.setTitle("Your annual leave");
                } else if (Objects.equals(updatedLeave.getLeaveType().getId(), "SICK_LEAVE")) {
                    userNotification.setTitle("Your sick leave");
                    userNotification.setType("SICK_LEAVE");
                } else if (Objects.equals(updatedLeave.getLeaveType().getId(), "MATERNITY_LEAVE")) {
                    userNotification.setTitle("Your maternity leave");
                    userNotification.setType("MATERNITY_LEAVE");
                } else if (Objects.equals(updatedLeave.getLeaveType().getId(), "WORK_RELATED_LEAVE")) {
                    userNotification.setTitle("Your work related leave");
                    userNotification.setType("WORK_RELATED_LEAVE");
                } else {
                    userNotification.setTitle("Your special leave");
                    userNotification.setType("SPECIAL_LEAVE");
                }
                userNotification.setDuration(String.valueOf(updatedLeave.getWorkDayFraction()));
                userNotification.setStartDate(updatedLeave.getStartDate());
                userNotification.setEndDate(updatedLeave.getEndDate());
                userNotification.setContent("Request leave for " + updatedLeave.getWorkDayFraction() + " days off on "
                        + dateRange + "\nReason is " + updatedLeave.getReason());
                userNotification.setSender(loggedInUser);
                userNotification.setStatus(updatedLeave.getStatus().toString());
                userNotification.setCreatedDate(LocalDateTime.now());
                userNotification.setRequestId(updatedLeave.getId());
                UserNotification savedUserNotification = notificationService.savedUserNotification(userNotification);

                User currentUser = updatedLeave.getUser();
                UserNotificationReceiver userNotificationReceiver = new UserNotificationReceiver();
                userNotificationReceiver.setNotification(savedUserNotification);
                userNotificationReceiver.setReceiver(currentUser);
                userNotificationReceiver.setStatus(String.valueOf(updatedLeave.getStatus()));
                userNotificationReceiver.setCreatedDate(LocalDateTime.now());
                userNotificationReceiver.setUpdatedDate(LocalDateTime.now());
                userNotificationReceiverRepository.save(userNotificationReceiver);

                List<String> token = tokensByUserId.getOrDefault(currentUser.getId(), new ArrayList<>());

                List<UserNotificationReceiver> listUserRec = new ArrayList<>();
                listUserRec.add(userNotificationReceiver);
                savedUserNotification.setReceivers(listUserRec);

                String pushBody = "Your request leave for " + updatedLeave.getWorkDayFraction() + " days off on "
                        + dateRange + " was " + updatedLeave.getStatus().name().toLowerCase();
                boolean shouldSendPush;
                if (isHrAdmin || leaveStatus.equals(LeaveStatus.REJECTED) || approverIds.size() == 1) {
                    shouldSendPush = true;
                } else {
                    long approvalsFromApprovers2 = updatedLeave.getManagerApprovals().entrySet().stream()
                            .filter(e -> e.getValue() == LeaveStatus.ACCEPTED
                                    && approverIds.contains(e.getKey().getId()))
                            .count();
                    shouldSendPush = approvalsFromApprovers2 == approverIds.size() && approverIds.size() > 0;
                }

                if (shouldSendPush) {
                    final List<String> pushTokens = token;
                    final String pushTitle = userNotification.getTitle();
                    final String pushImage = loggedInUser.getProfilePhoto();
                    final Long pushUserId = currentUser.getId();

                    CompletableFuture.runAsync(() -> {
                        try {
                            if (!pushTokens.isEmpty()) {
                                NotificationRequest notificationRequest = new NotificationRequest();
                                notificationRequest.setTitle(pushTitle);
                                notificationRequest.setBody(pushBody);
                                notificationRequest.setImage(pushImage);
                                notificationRequest.setToken(pushTokens);
                                notificationService.pushNotification(notificationRequest);
                            }
                        } catch (Exception e) {
                            log.warn("Firebase push notification failed: {}", e.getMessage());
                        }
                        try {
                            WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                            webPushRequest.setTitle(pushTitle);
                            webPushRequest.setBody(pushBody);
                            webPushRequest.setImage(pushImage);
                            webPushRequest.setUserIds(List.of(pushUserId));
                            notificationService.sendWebPushNotification(webPushRequest);
                        } catch (Exception e) {
                            log.warn("Web push notification failed: {}", e.getMessage());
                        }
                    });
                }
            }
        }
    }

    /**
     * Send email notification to managers/HR when user submits a leave request.
     */
    private void sendLeaveRequestEmail(Leave leave) {
        // Collect all recipients: approvers (managers) and HR
        Set<User> recipients = new HashSet<>();

        // Add approvers (managers)
        if (leave.getApprover() != null && !leave.getApprover().isEmpty()) {
            recipients.addAll(leave.getApprover());
        }

        // Add HR users
        try {
            // Get HR users with HR_ADMIN role
            // Only HR admins of the requester's company
            String orgId = CompanySettings.orgOf(leave.getUser());
            List<User> hrUsers = userRepository.findAllByRoles(Role.HR_ADMIN).stream()
                    .filter(u -> orgId != null && u.getOrganization() != null
                            && orgId.equals(u.getOrganization().getId()))
                    .toList();
            recipients.addAll(hrUsers);

            // Also try to get HR from the company's HR department
            Department hrDepartment = orgId == null ? null
                    : departmentRepository.findByNameAndOrganization("HR", leave.getUser().getOrganization()).orElse(null);
            if (hrDepartment != null) {
                String hrId = userRepository.findCeoIdOrHrIdInOrganization(hrDepartment.getName(), orgId);
                if (hrId != null && !hrId.isEmpty()) {
                    userRepository.findByLoginIdAndOrganization_Id(hrId, orgId).ifPresent(recipients::add);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to get HR users for email notification: {}", e.getMessage());
        }

        // If no recipients found, use test email
        if (recipients.isEmpty()) {
            log.warn("No recipients found for leave request email. Using test email.");
            recipients.add(null); // Will use test email below
        }

        // Prepare email content
        String subject = "New Leave Request - " + leave.getUser().getFullName();
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy");
        String startDate = leave.getStartDate().format(dateFormatter);
        String endDate = leave.getEndDate().format(dateFormatter);
        String appliedDate = leave.getAppliedDate() != null ? leave.getAppliedDate().format(dateFormatter) : "N/A";

        String message = "Dear Manager/HR,\n\n" +
                "A new leave request has been submitted and requires your review.\n\n" +
                "Employee: " + leave.getUser().getFullName() + "\n" +
                "Applied Date: " + appliedDate + "\n" +
                "Start Date: " + startDate + "\n" +
                "End Date: " + endDate + "\n" +
                "Start Shift: " + leave.getStartShift() + "\n" +
                "End Shift: " + leave.getEndShift() + "\n" +
                "Work Days: " + leave.getWorkDayFraction() + " days\n" +
                "Type: " + leave.getLeaveType().getId() + "\n" +
                "Reason: " + leave.getReason() + "\n\n" +
                "Status: " + leave.getStatus() + "\n\n" +
                "Please review and approve/reject this request in the system.\n\n" +
                "Best Regards,\nKosign HRMS";

        // Send email to all recipients
        for (User recipient : recipients) {
            String email = null;
            if (recipient != null && recipient.getEmail() != null && !recipient.getEmail().isBlank()) {
                email = recipient.getEmail();
            }
            try {
                emailService.sendEmail(email, subject, message);
                log.info("Sent leave request email to: {}", email);
            } catch (Exception e) {
                log.error("Failed to send email to {}: {}", email, e.getMessage());
            }
        }
    }

    private void sendLeaveApprovalEmail(Leave leave) {
        String email = (leave.getUser().getEmail() != null && !leave.getUser().getEmail().isBlank())
                ? leave.getUser().getEmail()
                : null;
        String subject = "Leave Request " + leave.getStatus();
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy");
        Map<String, Object> model = new HashMap<>();
        model.put("userFullName", leave.getUser().getFullName());
        model.put("status", leave.getStatus().name());
        model.put("startDate", leave.getStartDate() != null ? leave.getStartDate().format(dateFormatter) : "");
        model.put("endDate", leave.getEndDate() != null ? leave.getEndDate().format(dateFormatter) : "");
        model.put("leaveType", leave.getLeaveType() != null ? leave.getLeaveType().getId() : "");
        model.put("reason", leave.getReason() != null ? leave.getReason() : "");
        try {
            emailService.sendHtmlEmail(email, subject, "email/leave-approval-to-user", model);
        } catch (Exception e) {
            log.warn("Failed to send leave approval email to user: {}", e.getMessage());
        }
    }

    // public boolean updateLeaveStatus(Long[] leaveIds, String leaveStatus) {
    // User loggedInUser = userService.getLoggedInUser();
    //
    // //update status to accepted or rejected wit
    // leaveRepository.updateLeaveStatus(
    // leaveStatus,
    // leaveIds,
    // loggedInUser.getId(),
    // loggedInUser.getLoginId(),
    // loggedInUser.getRoles().contains(Role.HR_ADMIN)
    // );
    //
    // // save leave to Table leave_history
    // //this will be working in the background (synchronously)
    // List<Leave> leaves = leaveRepository.findAllById(List.of(leaveIds));
    // serviceAsync.saveLeaveHistoryRecordAsync(leaves,
    // userService.getLoggedInUser());
    //
    // //send message to leave all requesters
    // //this will be working in the background (synchronously)
    // serviceAsync.sendBulkLeaveApprovalEmailAsync(leaves,
    // loggedInUser.getRoles().contains(Role.HR_ADMIN));
    //
    // //send notification
    // serviceAsync.sendBulkNotificationAsync(
    // leaves,
    // userService.getLoggedInUser(),
    // loggedInUser.getRoles().contains(Role.HR_ADMIN));
    //
    // return true;
    // }

    /**
     * Fills {@code leaveRequest.approver} from manager hierarchy.
     * Caller must ensure {@code managerDtos} is non-null and non-empty, or call
     *  first.
     */
    public void setApproversFromManagerDtos(Leave leaveRequest, List<ManagerDto> managerDtos) {
        if (managerDtos == null || managerDtos.isEmpty()) {
            throw new NullPointerExceptionClass(
                    "Approver is required, please contact your admin.");
        }

        List<String> loginIds = managerDtos.stream()
                .map(ManagerDto::getLoginId)
                .filter(id -> id != null && !id.isEmpty())
                .toList();

        if (loginIds.isEmpty()) {
            throw new NullPointerExceptionClass("Approver is required, please contact your admin.");
        }

        // Approvers must be in the requester's company (login ids repeat across companies)
        List<User> managers = usersByLoginIdsInCompany(loginIds, CompanySettings.orgOf(leaveRequest.getUser()));
        if (managers.size() != loginIds.size()) {
            Set<String> foundIds = managers.stream().map(User::getLoginId).collect(Collectors.toSet());
            List<String> missing = loginIds.stream().filter(id -> !foundIds.contains(id)).toList();
            throw new EntityNotFoundException("Manager not found with loginId: " + missing);
        }

        Map<String, User> managerMap = managers.stream()
                .collect(Collectors.toMap(User::getLoginId, u -> u));

        List<User> orderedApprovers = managerDtos.stream()
                .filter(dto -> dto.getLoginId() != null && !dto.getLoginId().isEmpty())
                .map(dto -> managerMap.get(dto.getLoginId()))
                .filter(Objects::nonNull)
                .toList();

        if (orderedApprovers.isEmpty()) {
            throw new NullPointerExceptionClass(
                    "Approver is required, please contact your admin.");
        }
        leaveRequest.setApprover(new ArrayList<>(orderedApprovers));
    }

    /**
     * Returns the next approver in the approval line for this leave (first in approver list
     * who has not yet approved/rejected). Used so only the next manager sees the request.
     */
    private User getNextApproverForLeave(Leave leave) {
        if (leave.getApprover() == null || leave.getApprover().isEmpty()) {
            return null;
        }
        for (User approver : leave.getApprover()) {
            boolean hasActed = leave.getManagerApprovals() != null
                    && leave.getManagerApprovals().keySet().stream()
                            .anyMatch(u -> u.getId().equals(approver.getId()));
            if (!hasActed) {
                return approver;
            }
        }
        return null;
    }

    /**
     * For MANAGER_ADMIN: show request if (1) manager is next in line, or (2) manager has
     * already approved so they can see PENDING "waiting for next manager", or (3) status is final.
     */
    private boolean leaveVisibleToManager(Leave leave, User manager) {
        boolean isApprover = leave.getApprover() != null
                && leave.getApprover().stream().anyMatch(a -> a.getId().equals(manager.getId()));
        if (!isApprover) {
            return false;
        }
        if (leave.getStatus() == LeaveStatus.REQUEST || leave.getStatus() == LeaveStatus.PENDING) {
            User next = getNextApproverForLeave(leave);
            boolean isNextApprover = next != null && next.getId().equals(manager.getId());
            boolean hasAlreadyApproved = leave.getManagerApprovals() != null
                    && leave.getManagerApprovals().entrySet().stream()
                            .anyMatch(e -> e.getKey().getId().equals(manager.getId())
                                    && e.getValue() == LeaveStatus.ACCEPTED);
            return isNextApprover || hasAlreadyApproved;
        }
        return true;
    }

    public LeaveRequestSummaryResponseDTO getAllLeavRequest(LocalDate startDate, LocalDate endDate, int page, int size,
            String sortDirection, String dvsn_CD) {
        User user = userService.getLoggedInUser();
        // For HR_ADMIN, we use the custom sorting defined in the repository's native
        // query.
        // We pass a simple PageRequest without Sort to avoid conflicts with the custom
        // ORDER BY in the query.
        Pageable pageable = PageRequest.of(page, size);

        if (user.getRoles().contains(Role.HR_ADMIN)) {
            String orgId = currentCompany.id();
            Page<Leave> leaves = leaveRepository.findAllByRequestDateBetween(startDate, endDate, dvsn_CD, orgId, pageable);

            // Get all leaves in date range for counting (without pagination)
            List<Leave> allLeavesInRange = leaveRepository.findAllLeaveInTimeframe(dvsn_CD, startDate, endDate, orgId);

            // Calculate counts
            long requestCount = allLeavesInRange.stream()
                    .filter(leave -> !leave.getUser().getId().equals(user.getId()))
                    .filter(leave -> leave.getStatus() == LeaveStatus.REQUEST)
                    .count();

            long pendingCount = allLeavesInRange.stream()
                    .filter(leave -> !leave.getUser().getId().equals(user.getId()))
                    .filter(leave -> leave.getStatus() == LeaveStatus.PENDING)
                    .count();

            long rejectedCount = allLeavesInRange.stream()
                    .filter(leave -> !leave.getUser().getId().equals(user.getId()))
                    .filter(leave -> leave.getStatus() == LeaveStatus.REJECTED)
                    .count();

            long acceptedCount = allLeavesInRange.stream()
                    .filter(leave -> !leave.getUser().getId().equals(user.getId()))
                    .filter(leave -> leave.getStatus() == LeaveStatus.ACCEPTED)
                    .count();

            // Total count = REQUEST + PENDING only
            long totalCount = requestCount + pendingCount;

            List<LeaveResponseDTO> filteredResponses = leaves.getContent().stream()
                    .filter(leave -> !leave.getUser().getId().equals(user.getId()))
                    .map(this::convertToResponseDTO)
                    .toList();

            Page<LeaveResponseDTO> pageResult = new PageImpl<>(filteredResponses, pageable, leaves.getTotalElements());
            return new LeaveRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                    acceptedCount, totalCount);

        } else if (user.getRoles().contains(Role.MANAGER_ADMIN)) {
            if (!user.getRoles().contains(Role.MANAGER_ADMIN)) {
                throw new ForbiddenException("You do not have permission to view this resource");
            }

            // Get leave requests where user is an approver only
            List<Leave> approverLeaves = leaveRepository.findByApprover_IdAndUser_Organization_Id(user.getId(),
                    currentCompany.id());

            // Filter: date range, user is approver, and (for REQUEST/PENDING) only show if
            // this manager is the next in approval line (M1 first, then M2 after M1 approves, then M3)
            List<Leave> filteredApproverLeaves = approverLeaves.stream()
                    .filter(leave -> {
                        // Check date range
                        boolean inDateRange = !leave.getStartDate().isAfter(endDate) &&
                                !leave.getEndDate().isBefore(startDate);
                        if (!inDateRange) {
                            return false;
                        }
                        // Only show request to this manager if they are next in line or status is final
                        return leaveVisibleToManager(leave, user);
                    })
                    .sorted((l1, l2) -> {
                        Map<LeaveStatus, Integer> priorityMap = Map.of(
                                LeaveStatus.REQUEST, 1,
                                LeaveStatus.PENDING, 2,
                                LeaveStatus.REJECTED, 3,
                                LeaveStatus.ACCEPTED, 4);
                        int p1 = priorityMap.getOrDefault(l1.getStatus(), 5);
                        int p2 = priorityMap.getOrDefault(l2.getStatus(), 5);
                        if (p1 != p2) {
                            return Integer.compare(p1, p2);
                        }
                        return l2.getAppliedDate().compareTo(l1.getAppliedDate()); // DESC
                    })
                    .toList();

            // Calculate counts
            long requestCount = filteredApproverLeaves.stream()
                    .filter(leave -> leave.getStatus() == LeaveStatus.REQUEST)
                    .count();

            long pendingCount = filteredApproverLeaves.stream()
                    .filter(leave -> leave.getStatus() == LeaveStatus.PENDING)
                    .count();

            long rejectedCount = filteredApproverLeaves.stream()
                    .filter(leave -> leave.getStatus() == LeaveStatus.REJECTED)
                    .count();

            long acceptedCount = filteredApproverLeaves.stream()
                    .filter(leave -> leave.getStatus() == LeaveStatus.ACCEPTED)
                    .count();

            // Total count = REQUEST + PENDING only
            long totalCount = requestCount + pendingCount;

            // Apply pagination manually
            int start = (int) pageable.getOffset();
            int end = Math.min((start + pageable.getPageSize()), filteredApproverLeaves.size());
            List<Leave> paginatedLeaves = start < filteredApproverLeaves.size()
                    ? filteredApproverLeaves.subList(start, end)
                    : new ArrayList<>();

            // Convert to response DTOs
            List<LeaveResponseDTO> responseDTOs = paginatedLeaves.stream()
                    .map(this::convertToResponseDTO)
                    .collect(Collectors.toList());

            // Create a new PageImpl with the filtered and paginated results
            Page<LeaveResponseDTO> pageResult = new PageImpl<>(responseDTOs, pageable, filteredApproverLeaves.size());
            return new LeaveRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                    acceptedCount, totalCount);

        } else {
            throw new ForbiddenException("You do not have permission to view this resource");
        }
    }

    public Optional<Leave> getLeaveRequestByIdAndUserId(Long leave_Id, Long userId) {
        Optional<Leave> leaveOptional = leaveRepository.findByIdAndUser_Id(leave_Id, userId)
                .filter(l -> currentCompany.owns(l.getUser()));
        if (leaveOptional.isPresent()) {
            return leaveOptional;
        } else {
            throw new NotFoundExceptionClass(" UserId and Leave_id is not found");
        }

    }

    /**
     * Creates a new leave request for the logged-in user.
     * This method handles the complete workflow of requesting leave including
     * validation,
     * overlap checking, notification setup, and response generation.
     *
     * @param leaveRequestDTO The leave request data containing all necessary
     *                        information
     * @return LeaveResponseDTO The response containing the created leave request
     *         details
     */
    @Transactional
    private void checkEnoughDays(User user, LeaveType leaveType, int year, double requested, String orgId) throws Exception {
        Map<String, Object> status = leaveBalanceService.getObject().getLeaveStatus(year);
        Map<String, Double> available = new HashMap<>();
        status.forEach((k, v) -> {
            if (k.endsWith("_available") && v instanceof Number n) available.put(k.substring(0, k.length() - "_available".length()), n.doubleValue());
        });
        Map<String, Double> waiting = new HashMap<>();
        for (Object[] r : leaveRepository.sumDayFractionByUserAndStatusesGroupByLeaveType(
                user, List.of(LeaveStatus.REQUEST, LeaveStatus.PENDING), year)) {
            waiting.put(((String) r[0]).toLowerCase(), r[1] == null ? 0.0 : ((Number) r[1]).doubleValue());
        }
        double advance = rules.getObject().num(orgId, "leave", "advanceDays");
        double left = LeaveBalanceCheck.requestable(leaveType.getId().toLowerCase(), available, waiting, advance);
        if (requested > left + 1e-9) {
            double held = waiting.values().stream().mapToDouble(Double::doubleValue).sum();
            throw new BadRequestException(String.format(
                    "Not enough %s: you asked for %s day(s) but can request %s%s. Choose fewer days or another leave type.",
                    leaveType.getName(), LeaveBalanceCheck.days(requested), LeaveBalanceCheck.days(Math.max(0, left)),
                    held > 0 ? " (requests waiting for approval hold " + LeaveBalanceCheck.days(held) + ")" : ""));
        }
    }

    public LeaveResponseDTO requestLeave(LeaveRequestDTO leaveRequestDTO) throws Exception {
        LocalDateTime createDate = LocalDateTime.now();
        User user = userService.getLoggedInUser();

        String orgId = CompanySettings.orgOf(user);

        LeaveType leaveType = leaveTypeRepository.findById(leaveRequestDTO.getLeaveTypeId())
                .orElseThrow(() -> new NotFoundExceptionClass("Leave type not found"));
        // Only leave types the company offers
        if (orgId != null && companySettings.leaveTypesFor(orgId).stream()
                .noneMatch(t -> Objects.equals(t.getId(), leaveType.getId()))) {
            throw new NotFoundExceptionClass("Leave type not found");
        }

        // ── Q1: Load the company's holidays once (reused across validation + calculation) ──
        Set<String> holidayDates = loadHolidayDates(orgId);

        validateNotWeekendOrHoliday(leaveRequestDTO.getStartDate(), "StartDate", holidayDates);
        validateNotWeekendOrHoliday(leaveRequestDTO.getEndDate(), "EndDate", holidayDates);

        LocalDate startDate = leaveRequestDTO.getStartDate();
        LocalDate endDate = leaveRequestDTO.getEndDate();

        double workdayFraction = calculateWorkdayFraction(startDate, endDate,
                leaveRequestDTO.getStartShift(), leaveRequestDTO.getEndShift(), holidayDates);

        // Leave policy of the company (Settings → Leave → Policy)
        if ("SICK_LEAVE".equals(leaveRequestDTO.getLeaveTypeId())) {
            double minDays = rules.getObject().num(orgId, "leave", "sickMinDays");
            if (workdayFraction < minDays) {
                throw new BadRequestException("Sick leave must be at least " + days(minDays) + " days.");
            }
        }

        if ("SPECIAL_LEAVE".equals(leaveRequestDTO.getLeaveTypeId())) {
            double maxDays = rules.getObject().num(orgId, "leave", "specialMaxDays");
            if (workdayFraction > maxDays) {
                throw new BadRequestException("Special leave cannot be more than " + days(maxDays) + " days.");
            }
        }

        // ── Q2: Single range query replaces per-day overlap loop ──
        boolean hasOverlappingLeave = leaveRepository.existsByUserIdAndDateRangeAndOverlappingShifts(
                user.getId(),
                startDate,
                endDate,
                leaveRequestDTO.getStartShift(),
                leaveRequestDTO.getEndShift(),
                LeaveStatus.REJECTED
        );
        if (hasOverlappingLeave) {
            throw new BadRequestException("Cannot request leave with overlapping shifts");
        }

        // Leave days can only be used inside the period HR generated them for; afterwards they have expired.
        LeaveBalance b = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, startDate.getYear()).orElse(null);
        if (b != null) {
            if (b.getValidUntil() != null && endDate.isAfter(b.getValidUntil())) {
                throw new BadRequestException(String.format(
                        "Your %s days for %d expire%s on %s. Choose days up to that date.", leaveType.getName(),
                        b.getYear(), b.getValidUntil().isBefore(LocalDate.now()) ? "d" : "", b.getValidUntil()));
            }
            if (b.getValidFrom() != null && startDate.isBefore(b.getValidFrom())) {
                throw new BadRequestException(String.format(
                        "Your %s days for %d can be used from %s.", leaveType.getName(), b.getYear(), b.getValidFrom()));
            }
        }

        // Enough days left? Requests waiting for approval hold their days too. Only leave types with a balance.
        if (b != null) {
            checkEnoughDays(user, leaveType, startDate.getYear(), workdayFraction, orgId);
        }

        Leave leave = new Leave();
        leave.setUser(user);

        if (leaveRequestDTO.getStartDate() == null || leaveRequestDTO.getStartDate().toString().isEmpty()
                || leaveRequestDTO.getStartDate().toString().isBlank()) {
            throw new NullPointerExceptionClass("Start date can not be null or blank");
        } else {
            leave.setStartDate(leaveRequestDTO.getStartDate());
        }

        if (leaveRequestDTO.getEndDate() == null || leaveRequestDTO.getEndDate().toString().isEmpty()
                || leaveRequestDTO.getEndDate().toString().isBlank()) {
            throw new NullPointerExceptionClass("End date can not be blank or null");
        } else {
            leave.setEndDate(leaveRequestDTO.getEndDate());
        }

        if (leaveRequestDTO.getReason() == null || leaveRequestDTO.getReason().isBlank()) {
            throw new NullPointerExceptionClass("Reason can not be blank or null");
        } else {
            leave.setReason(leaveRequestDTO.getReason());
        }

        if (leaveRequestDTO.getStartShift() == null || leaveRequestDTO.getStartShift().toString().isEmpty()
                | leaveRequestDTO.getStartShift().toString().isBlank()) {
            throw new NullPointerExceptionClass("StartShift can not be blank or null");
        } else {
            leave.setStartShift(leaveRequestDTO.getStartShift());
        }

        if (leaveRequestDTO.getEndShift() == null || leaveRequestDTO.getEndShift().toString().isBlank()) {
            throw new NullPointerExceptionClass("EndShift can not be blank or null");
        } else {
            leave.setEndShift(leaveRequestDTO.getEndShift());
        }

        if (Objects.equals(leaveRequestDTO.getFile(), "string") || Objects.equals(leaveRequestDTO.getFile(), null)
                || Objects.equals(leaveRequestDTO.getFile(), "")) {
            leave.setFile("");
        } else {
            if (leaveRequestDTO.getFile().length() > 45) {
                leave.setFile(leaveRequestDTO.getFile().substring(49));
            } else {
                leave.setFile(leaveRequestDTO.getFile());
            }
        }

        List<ManagerDto> managerDtos = findLevelManager.getApprovers(user, com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType.LEAVE);
        if (managerDtos == null) {
            managerDtos = Collections.emptyList();
        }

        if (leaveRequestDTO.getApproverLoginId() != null && !leaveRequestDTO.getApproverLoginId().isEmpty()) {
            if (managerDtos.isEmpty()) {
                throw new NullPointerExceptionClass(
                        "You have no approver in the system. Please contact your admin to assign a manager.");
            }
            List<User> approver = usersByLoginIdsInCompany(leaveRequestDTO.getApproverLoginId(), orgId);
            if (approver.size() != leaveRequestDTO.getApproverLoginId().size()) {
                throw new NotFoundExceptionClass("Approver not found");
            }
            Set<String> managerLoginIds = managerDtos.stream()
                    .map(ManagerDto::getLoginId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            List<String> invalidApprovers = leaveRequestDTO.getApproverLoginId().stream()
                    .filter(id -> !managerLoginIds.contains(id))
                    .toList();
            if (!invalidApprovers.isEmpty()) {
                throw new ForbiddenException("Approvers are not in your manager hierarchy: " + invalidApprovers);
            }
            List<User> orderedApprovers = new ArrayList<>();
            for (ManagerDto managerDto : managerDtos) {
                approver.stream()
                        .filter(a -> a.getLoginId().equals(managerDto.getLoginId()))
                        .findFirst()
                        .ifPresent(orderedApprovers::add);
            }
            if (orderedApprovers.isEmpty()) {
                throw new ForbiddenException(
                        "None of the selected approvers match your manager hierarchy order. Please contact your admin.");
            }
            leave.setApprover(orderedApprovers);
        } else {
            if (managerDtos.isEmpty()) {
                throw new NullPointerExceptionClass(
                        "Approver is required, please contact your admin.");
            }
            setApproversFromManagerDtos(leave, managerDtos);
        }

        leave.setLeaveType(leaveType);
        leave.setStatus(LeaveStatus.REQUEST);
        leave.setAppliedDate(LocalDate.now());
        leave.setCreatedAt(createDate);
        leave.setUpdatedAt(createDate);

        if (leaveRequestDTO.getReferrerLoginIds() != null && !leaveRequestDTO.getReferrerLoginIds().isBlank()) {
            User referrers = userRepository.findByLoginIdAndOrganization_Id(leaveRequestDTO.getReferrerLoginIds(), orgId)
                    .orElseThrow(() -> new NotFoundExceptionClass("Referrers not found"));
            leave.setReferrers(referrers);
        } else {
            throw new NullPointerExceptionClass("Referrer can not be null or blank");
        }

        leave.setWorkDayFraction(workdayFraction);

        UserNotification userNotification = new UserNotification();
        switch (leaveRequestDTO.getLeaveTypeId()) {
            case "ANNUAL_LEAVE" -> {
                userNotification.setType("ANNUAL_LEAVE");
                userNotification.setTitle("Your annual leave");
            }
            case "SICK_LEAVE" -> {
                userNotification.setTitle("Your sick leave");
                userNotification.setType("SICK_LEAVE");
            }
            case "MATERNITY_LEAVE" -> {
                userNotification.setTitle("Your maternity leave");
                userNotification.setType("MATERNITY_LEAVE");
            }
            case "WORK_RELATED_LEAVE" -> {
                userNotification.setTitle("Your work related leave");
                userNotification.setType("WORK_RELATED_LEAVE");
            }
            default -> {
                userNotification.setTitle("Your special leave");
                userNotification.setType("SPECIAL_LEAVE");
            }
        }

        List<User> finalApprovers = leave.getApprover();
        List<String> requestedApproverIds = leaveRequestDTO.getApproverLoginId();
        List<String> finalApproverIds = finalApprovers.stream()
                .map(User::getLoginId)
                .toList();
        List<String> missingApprovers = requestedApproverIds.stream()
                .filter(id -> !finalApproverIds.contains(id))
                .toList();
        if (!missingApprovers.isEmpty()) {
            log.warn("Some requested approvers were not found or filtered out: {}", missingApprovers);
        }

        Leave savedLeave = leaveRepository.save(leave);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy");
        String start = savedLeave.getStartDate().format(formatter);
        String end = savedLeave.getEndDate().format(formatter);
        String dateRange = start + " - " + end;

        userNotification.setDuration(String.valueOf(savedLeave.getWorkDayFraction()));
        userNotification.setStartDate(savedLeave.getStartDate());
        userNotification.setEndDate(savedLeave.getEndDate());
        userNotification.setContent("Request leave for " + savedLeave.getWorkDayFraction() + " days off on " + dateRange
                + "\nReason is " + savedLeave.getReason());
        userNotification.setSender(user);
        userNotification.setRequestId(savedLeave.getId());
        userNotification.setStatus(savedLeave.getStatus().toString());
        userNotification.setCreatedDate(LocalDateTime.now());

        // Build receivers in memory (no individual saves)
        List<UserNotificationReceiver> listUserRec = new ArrayList<>();
        for (User userRec : leave.getApprover()) {
            UserNotificationReceiver receiver = new UserNotificationReceiver();
            receiver.setNotification(userNotification);
            receiver.setReceiver(userRec);
            receiver.setStatus(savedLeave.getStatus().toString());
            receiver.setCreatedDate(LocalDateTime.now());
            receiver.setUpdatedDate(LocalDateTime.now());
            listUserRec.add(receiver);
        }
        userNotification.setReceivers(listUserRec);

        // ── Single save: notification + receivers via cascade ──
        UserNotification savedUserNotification = notificationService.savedUserNotification(userNotification);

        // ── Q3: Batch load device tokens for all approvers (1 query instead of N) ──
        List<Long> approverUserIds = leave.getApprover().stream().map(User::getId).toList();
        List<String> token = notificationRepository.findByUserIdIn(approverUserIds).stream()
                .map(NotificationModel::getDeviceToken)
                .filter(Objects::nonNull)
                .toList();

        String pushBody = savedLeave.getUser().getName() + " request leave for " + savedLeave.getWorkDayFraction()
                + " days off on " + dateRange + "\nReason is " + savedLeave.getReason();
        final String pushTitle = savedUserNotification.getTitle();
        final String pushImage = user.getProfilePhoto();

        CompletableFuture.runAsync(() -> {
            try {
                if (!token.isEmpty()) {
                    NotificationRequest notificationRequest = new NotificationRequest();
                    notificationRequest.setTitle(pushTitle);
                    notificationRequest.setBody(pushBody);
                    notificationRequest.setImage(pushImage);
                    notificationRequest.setToken(token);
                    notificationService.pushNotification(notificationRequest);
                }
            } catch (Exception e) {
                log.warn("Firebase push notification failed for leave request: {}", e.getMessage());
            }
            try {
                WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                webPushRequest.setTitle(pushTitle);
                webPushRequest.setBody(pushBody);
                webPushRequest.setImage(pushImage);
                webPushRequest.setUserIds(approverUserIds);
                notificationService.sendWebPushNotification(webPushRequest);
            } catch (Exception e) {
                log.warn("Web push notification failed for leave request: {}", e.getMessage());
            }
        });

        return convertToResponseDTO(savedLeave);
    }

    private LeaveResponseDTO convertToResponseDTO(Leave leave) {
        LeaveResponseDTO responseDTO = new LeaveResponseDTO();
        responseDTO.setId(leave.getId());

        // Convert full User to UserDto for the requester (with manager hierarchy for
        // main user)
        responseDTO.setUser(DtoConverter.convertUserToUserDTO(leave.getUser(), true)); // true = include manager
                                                                                       // hierarchy

        responseDTO.setLeaveTypeId(leave.getLeaveType().getId());
        responseDTO.setStartDate(leave.getStartDate());
        responseDTO.setEndDate(leave.getEndDate());
        responseDTO.setReason(leave.getReason());
        responseDTO.setStatus(leave.getStatus().toString());
        responseDTO.setAppliedDate(leave.getAppliedDate());
        responseDTO.setStartShift(leave.getStartShift());
        responseDTO.setStartShiftName(leave.getStartShift().toString());
        responseDTO.setEndShift(leave.getEndShift());
        responseDTO.setEndShiftName(leave.getEndShift().toString());
        responseDTO.setWorkDayFraction(leave.getWorkDayFraction());
        responseDTO.setFile(leave.getFile());

        // Include manager approval/rejection with date per manager (from leave_history when they acted)
        if (leave.getManagerApprovals() != null && !leave.getManagerApprovals().isEmpty()) {
            Map<Long, LocalDate> managerIdToActionDate = new HashMap<>();
            List<LeaveHistory> histories = leaveHistoryRepository.findByLeaveOrderByModificationTimestampDesc(leave);
            for (LeaveHistory h : histories) {
                if (h.getModifiedBy() != null && h.getModifiedBy().getId() != null) {
                    managerIdToActionDate.putIfAbsent(h.getModifiedBy().getId(),
                            h.getModificationTimestamp().toLocalDate());
                }
            }
            LocalDate fallbackApproved = leave.getApprovedDate() != null ? leave.getApprovedDate()
                    : (leave.getUpdatedAt() != null ? leave.getUpdatedAt().toLocalDate() : null);
            LocalDate fallbackRejected = leave.getRejectedDate() != null ? leave.getRejectedDate()
                    : (leave.getUpdatedAt() != null ? leave.getUpdatedAt().toLocalDate() : null);

            List<ManagerApproveLineDTO> approvedManagers = leave.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == LeaveStatus.ACCEPTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(managerIdToActionDate.getOrDefault(e.getKey().getId(), fallbackApproved));
                        return dto;
                    })
                    .collect(Collectors.toList());

            List<ManagerApproveLineDTO> rejectedManagers = leave.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == LeaveStatus.REJECTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(managerIdToActionDate.getOrDefault(e.getKey().getId(), fallbackRejected));
                        return dto;
                    })
                    .collect(Collectors.toList());
            responseDTO.setManagerApproved(approvedManagers);
            responseDTO.setManagerRejected(rejectedManagers);
        }
        // Convert approvers to lightweight UserDto objects (without manager hierarchy
        // for performance)
        if (leave.getApprover() != null) {
            List<UserDto> approverDtos = leave.getApprover().stream()
                    .map(user -> DtoConverter.convertUserToUserDTO(user, false)) // false = no manager hierarchy
                    .collect(Collectors.toList());
            responseDTO.setApprover(approverDtos);
        }

        // Convert referrer to lightweight UserDto object (without manager hierarchy for
        // performance)
        if (leave.getReferrers() != null) {
            responseDTO.setReferrers(DtoConverter.convertUserToUserDTO(leave.getReferrers(), false)); // false = no
                                                                                                      // manager
                                                                                                      // hierarchy
        }

        responseDTO.setCreatedAt(leave.getCreatedAt());
        responseDTO.setUpdatedAt(leave.getUpdatedAt());
        return responseDTO;
    }

    /** Workday fraction using the signed-in user's company holidays (request context only). */
    public double calculateWorkdayFraction(LocalDate startDate, LocalDate endDate, WorkShift startShift,
            WorkShift endShift) {
        return calculateWorkdayFraction(startDate, endDate, startShift, endShift,
                loadHolidayDates(currentCompany.id()));
    }

    public List<Leave> getLeavesByApprover(String approverLoginId) {
        // Resolve the approver inside the signed-in user's company (login ids repeat across companies)
        return currentCompany.ownUserByLoginId(approverLoginId)
                .map(approver -> leaveRepository.findByApprover_IdAndUser_Organization_Id(approver.getId(),
                        currentCompany.id()))
                .orElseGet(ArrayList::new);
    }

    public Map<String, Double> getCountOfLeavesByLeaveType(int year) {
        List<Object[]> results = leaveRepository.sumDayFractionByStatusAndUserGroupByLeaveType(LeaveStatus.ACCEPTED,
                userService.getLoggedInUser(), year);
        Map<String, Double> leaveTypeCounts = new HashMap<>();
        for (Object[] result : results) {
            LeaveType leaveType = (LeaveType) result[0];
            Double count = (Double) result[1];
            leaveTypeCounts.put(leaveType.getId().toLowerCase(), count);
        }
        return leaveTypeCounts;
    }

    public Page<LeaveResponseDTO> getLoggedInUserLeaves(LocalDate startDate, LocalDate endDate, int page, int size,
            String sortDirection) throws Exception {
        User user = userService.getLoggedInUser();
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "startDate"));
        Page<Leave> leaves = leaveRepository.findByUserAndRequestDateBetween(user, startDate, endDate, pageable);
        return leaves.map(this::convertToResponseDTO);
    }

    public LeaveRequestSummaryResponseDTO getLoggedInUserLeavesWithCounts(LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) throws Exception {
        User user = userService.getLoggedInUser();
        Pageable pageable = PageRequest.of(page, size);
        Page<Leave> leaves = leaveRepository.findByUserAndRequestDateBetween(user, startDate, endDate, pageable);

        List<Leave> allInRange = leaveRepository.findByUserAndStartDateLessThanEqualAndEndDateGreaterThanEqual(user,
                endDate, startDate);
        long requestCount = allInRange.stream().filter(l -> l.getStatus() == LeaveStatus.REQUEST).count();
        long pendingCount = allInRange.stream().filter(l -> l.getStatus() == LeaveStatus.PENDING).count();
        long rejectedCount = allInRange.stream().filter(l -> l.getStatus() == LeaveStatus.REJECTED).count();
        long acceptedCount = allInRange.stream().filter(l -> l.getStatus() == LeaveStatus.ACCEPTED).count();
        long totalCount = requestCount + pendingCount;

        List<LeaveResponseDTO> content = leaves.getContent().stream().map(this::convertToResponseDTO).toList();
        Page<LeaveResponseDTO> pageResult = new PageImpl<>(content, pageable, leaves.getTotalElements());
        return new LeaveRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount, acceptedCount,
                totalCount);
    }

    public LeaveResponseDTO getLeaveById(Long leave_id) throws Exception {

        Leave leave = ownLeave(leave_id);
        return convertToResponseDTO(leave);

    }

    public List<LeaveResponseDTO> getLeaveByLeaveTypeId(String leaveTypeId) throws Exception {
        List<Leave> leaves = leaveRepository.findByLeaveType(leaveTypeId, currentCompany.id());
        if (leaves.isEmpty()) {
            throw new NotFoundExceptionClass("Leave type id not found");
        }

        return leaves.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByYearWithUserLogin(int year) throws Exception {
        User user = userService.getLoggedInUser();

        List<Leave> leaves = leaveRepository.findByUser(user);

        List<Leave> filterLeave = leaves.stream()
                .filter(leave -> leave.getStartDate().getYear() == year || leave.getEndDate().getYear() == year)
                .toList();

        return filterLeave.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByDepartment(Long departmentId, LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) throws Exception {
        Department department = ownDepartment(departmentId);
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "startDate"));
        Page<Leave> leaves = leaveRepository.findByDepartmentAndRequestDateBetween(department, startDate, endDate,
                pageable);
        return leaves.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByTeamMember(Long departmentId, LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) throws Exception {
        Department department = ownDepartment(departmentId);

        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "startDate"));
        Page<Leave> leaves = leaveRepository.findByDepartmentAndRequestDateBetween(department, startDate, endDate,
                pageable);
        List<Leave> filteredLeaves = leaves.stream()
                .filter(leave -> leave.getUser().getRoles() != null &&
                        !leave.getUser().getRoles().contains(Role.MANAGER_ADMIN))
                .toList();

        return filteredLeaves.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * This method gets all the users (LoggedIn user is excluded) from the specific
     * department who have taken leave
     * during the specific timeframe. However, HR is able to view all the leave form
     * all the departments
     * <p>
     * Example scenario: User is from Dept. Mobile R&D. He/she is looking for all
     * leaves in January, including :
     * - Department name,
     * - All users
     * - Specific Date Time
     * - All kinds of leave (past, current, future)
     * - Leave's status
     *
     * @return A list of {@link com.kosign.bizweb_lms.leave.dto.LeaveByUserListDTO}
     * @see LeaveRepository#findAllLeaveInTimeframe(String, LocalDate, LocalDate, String)
     */
    public List<LeaveByUserListDTO> getAllLeavesInTimeframe(
            LocalDate startDate,
            LocalDate endDate,
            String dvsn_CD) {
        // get info of logged in user
        User user = userService.getLoggedInUser();

        List<LeaveByUserListDTO> leaveByUserListDTOList = new ArrayList<>();
        List<Leave> allLeaves;

        // Case HR: display all departments
        if (user.getRoles().contains(Role.HR_ADMIN)) {
            allLeaves = leaveRepository.findAllLeaveInTimeframe(dvsn_CD, startDate, endDate, currentCompany.id());
        }
        // Case Manager, display only his/her department
        else {
            allLeaves = leaveRepository.findAllLeaveInTimeframe(user.getDepartment().getDepartmentCode(), startDate,
                    endDate, currentCompany.id());
        }
        for (Leave leave : allLeaves) {
            LeaveByUserListDTO leaveDto = new LeaveByUserListDTO();
            leaveDto.setLeaveId(leave.getId());
            leaveDto.setStartDate(leave.getStartDate());
            leaveDto.setEndDate(leave.getEndDate());
            leaveDto.setReason(leave.getReason());
            leaveDto.setStatus(leave.getStatus());
            leaveDto.setWorkDayFraction(leave.getWorkDayFraction());
            leaveDto.setStartShift(leave.getStartShift());
            leaveDto.setEndShift(leave.getEndShift());

            UserDto userDto = DtoConverter.convertUserToUserDTO(leave.getUser());
            leaveDto.setUser(userDto);

            leaveByUserListDTOList.add(leaveDto);
        }
        return leaveByUserListDTOList;
    }


    /**
     * HR deletes a leave request of their own company (any status). Its history and attachment go too;
     * days used are summed from leave rows, so the balance gives the days back by itself.
     */
    @Transactional
    public void deleteLeaveAsHr(Long leaveId) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null)
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sign in first.");
        if (me.getRoles() == null || !me.getRoles().contains(com.kosign.bizweb_lms.employee.model.Role.HR_ADMIN))
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.FORBIDDEN, "Only HR admins can delete leave requests.");
        Leave leave = leaveInCompany(leaveId, me.getOrganization().getId());
        removeLeave(leave);
    }

    /**
     * An employee cancels their own request before the final approval (REQUEST or PENDING). Like most HR
     * systems, the request is kept as CANCELLED with a history entry (an audit trail, and it can be sent
     * again from the list), and the approvers are told. Approved requests can only be changed by HR.
     */
    @Transactional
    public void cancelMyLeave(Long leaveId) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null)
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sign in first.");
        Leave leave = leaveInCompany(leaveId, me.getOrganization().getId());
        if (leave.getUser() == null || !leave.getUser().getId().equals(me.getId()))
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.NOT_FOUND, "Leave request not found.");
        LeaveStatus before = leave.getStatus();
        if (before != LeaveStatus.REQUEST && before != LeaveStatus.PENDING)
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.CONFLICT,
                    before == LeaveStatus.CANCELLED ? "This request is already cancelled."
                            : "This request is already decided. Ask HR to change it.");
        leave.setStatus(LeaveStatus.CANCELLED);
        leave.setUpdatedAt(LocalDateTime.now());
        leaveRepository.save(leave);

        LeaveHistory h = new LeaveHistory();
        h.setLeave(leave);
        h.setPreviousStatus(before);
        h.setCurrentStatus(LeaveStatus.CANCELLED);
        h.setPreviousStartDate(leave.getStartDate());
        h.setCurrentStartDate(leave.getStartDate());
        h.setPreviousEndDate(leave.getEndDate());
        h.setCurrentEndDate(leave.getEndDate());
        h.setPreviousWorkDayFraction(leave.getWorkDayFraction());
        h.setCurrentWorkDayFraction(leave.getWorkDayFraction());
        h.setModificationTimestamp(LocalDateTime.now());
        h.setModifiedBy(me);
        leaveHistoryRepository.save(h);

        if (leave.getApprover() == null || leave.getApprover().isEmpty()) return;
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM yyyy");
        String range = leave.getStartDate().equals(leave.getEndDate())
                ? leave.getStartDate().format(fmt)
                : leave.getStartDate().format(fmt) + " - " + leave.getEndDate().format(fmt);
        UserNotification n = new UserNotification();
        n.setType(leave.getLeaveType() != null ? leave.getLeaveType().getId() : "LEAVE");
        n.setTitle("Leave request cancelled");
        n.setContent(me.getName() + " cancelled their leave request for " + range + ".");
        n.setDuration(String.valueOf(leave.getWorkDayFraction()));
        n.setStartDate(leave.getStartDate());
        n.setEndDate(leave.getEndDate());
        n.setSender(me);
        n.setRequestId(leave.getId());
        n.setStatus(LeaveStatus.CANCELLED.toString());
        n.setCreatedDate(LocalDateTime.now());
        List<UserNotificationReceiver> receivers = new ArrayList<>();
        for (User approver : leave.getApprover()) {
            UserNotificationReceiver r = new UserNotificationReceiver();
            r.setNotification(n);
            r.setReceiver(approver);
            r.setStatus(LeaveStatus.CANCELLED.toString());
            r.setCreatedDate(LocalDateTime.now());
            r.setUpdatedDate(LocalDateTime.now());
            receivers.add(r);
        }
        n.setReceivers(receivers);
        notificationService.savedUserNotification(n);
        List<Long> ids = leave.getApprover().stream().map(User::getId).toList();
        String body = n.getContent();
        CompletableFuture.runAsync(() -> {
            try {
                WebPushNotificationRequest push = new WebPushNotificationRequest();
                push.setTitle("Leave request cancelled");
                push.setBody(body);
                push.setUserIds(ids);
                notificationService.sendWebPushNotification(push);
            } catch (Exception e) {
                log.warn("Web push for a cancelled leave failed: {}", e.getMessage());
            }
        });
    }

    /** Another company's leave answers as "not found". */
    private Leave leaveInCompany(Long leaveId, String orgId) {
        return leaveRepository.findById(leaveId)
                .filter(l -> l.getUser() != null && l.getUser().getOrganization() != null
                        && orgId.equals(l.getUser().getOrganization().getId()))
                .orElseThrow(() -> new com.kosign.bizweb_lms.common.exception.AuthException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Leave request not found."));
    }

    private void removeLeave(Leave leave) {
        leaveHistoryRepository.deleteAll(leaveHistoryRepository.findByLeaveOrderByModificationTimestampDesc(leave));
        String file = leave.getFile();
        leaveRepository.delete(leave);
        leaveRepository.flush();
        if (file != null && !file.isBlank()) {
            try {
                storageService.delete(file);
            } catch (Exception e) {
                log.warn("Leave {} deleted but its file could not be removed: {}", leave.getId(), e.getMessage());
            }
        }
    }
}
