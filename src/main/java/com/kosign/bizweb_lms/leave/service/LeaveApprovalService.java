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

/** Approving and rejecting leave requests, and setting their approvers. */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeaveApprovalService {

    private final LeaveRepository leaveRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ManageUseRepository manageUseRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;
    private final LeaveHistoryRepository leaveHistoryRepository;
    private final CurrentCompany currentCompany;
    private final LeaveRules leaveRules;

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

                boolean needsHrVerification = leaveRules.isHrVerifiedLeaveType(leave);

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
        List<User> managers = leaveRules.usersByLoginIdsInCompany(loginIds, CompanySettings.orgOf(leaveRequest.getUser()));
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
}
