package com.kosign.bizweb_lms.overtime.service;

import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.calendar.repository.PublicHolidayRespository;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.notification.dto.WebPushNotificationRequest;
import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import com.kosign.bizweb_lms.notification.repository.NotificationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationReceiverRepository;
import com.kosign.bizweb_lms.org.dto.ManagerApproveLineDTO;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.overtime.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.overtime.dto.OverTimeResponseDto;
import com.kosign.bizweb_lms.overtime.dto.OvertimeRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.overtime.model.OvertimeHistory;
import com.kosign.bizweb_lms.overtime.repository.OverTimeRequestRepository;
import com.kosign.bizweb_lms.overtime.repository.OvertimeHistoryRepository;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.common.async.ServiceAsync;
import com.kosign.bizweb_lms.common.exception.ForbiddenException;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.common.exception.NullPointerExceptionClass;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.overtime.model.OvertimeRequestTime;
import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.auth.service.EmailService;
import com.kosign.bizweb_lms.notification.service.NotificationService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.storage.StorageService;
import com.kosign.bizweb_lms.common.util.DurationFormatUtils;
import com.kosign.bizweb_lms.common.util.DtoConverter;
import com.kosign.bizweb_lms.org.service.FindLevelManager;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.common.tenant.CompanySettings;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import org.springframework.http.HttpStatus;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import static com.kosign.bizweb_lms.overtime.model.OverTimeType.*;

/** Approving and rejecting overtime requests (single, bulk and HR), and setting their approvers. */
@Slf4j
@Service
@RequiredArgsConstructor
public class OvertimeApprovalService {

    private final OverTimeRequestRepository overTimeRequestRepository;
    private final UserService userService;
    private final UserRepository userRepository;
    private final ManageUseRepository manageUseRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;
    private final ServiceAsync serviceAsync;
    private final OvertimeBalanceService overtimeBalanceService;
    private final CurrentCompany currentCompany;

    /**
     * Fills {@code overtimeRequest.approver} from manager hierarchy.
     * Caller should pass non-null non-empty {@code managerDtos}, or guard before calling.
     */
    public void setApproversFromManagerDtos(Overtime overtimeRequest, List<ManagerDto> managerDtos) {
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

        // Only managers of the requester's company (login IDs can repeat across companies)
        String requesterOrgId = overtimeRequest.getUser() != null ? OvertimeRules.orgIdOf(overtimeRequest.getUser()) : null;
        List<User> managers = userRepository.findAllByLoginIdIn(loginIds).stream()
                .filter(m -> requesterOrgId != null && requesterOrgId.equals(OvertimeRules.orgIdOf(m)))
                .toList();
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
        overtimeRequest.setApprover(new ArrayList<>(orderedApprovers));
    }

    @Transactional
    public void updateOverTimeStatus(List<Long> overtimeRequestIds, OverTimeStatus overTimeStatus) {
        User loggedInUser = userService.getLoggedInUser();

        if (!loggedInUser.getRoles().contains(Role.MANAGER_ADMIN) && !loggedInUser.getRoles().contains(Role.HR_ADMIN)) {
            throw new ForbiddenException(
                    "User is not authorized to update overtime request status. Only MANAGER_ADMIN or HR_ADMIN can update it.");
        }

        if (overTimeStatus == OverTimeStatus.REQUEST || overTimeStatus == OverTimeStatus.CANCELLED) {
            throw new IllegalArgumentException("Managers cannot set status to REQUEST. Use ACCEPTED or REJECTED.");
        }

        // ── Q1-Q3: Eager-fetch OT requests + all associations (3 queries, zero lazy loading) ──
        List<Overtime> overtimeRequests = overTimeRequestRepository.findAllByIdWithUser(overtimeRequestIds);
        if (overtimeRequests.isEmpty()) {
            throw new NotFoundExceptionClass("Overtime request id(s) not found");
        }
        // Every request must belong to the signed-in user's company
        for (Overtime ot : overtimeRequests) {
            currentCompany.requireOwn(ot.getUser());
            if (ot.getStatus() == OverTimeStatus.CANCELLED)
                throw new AuthException(HttpStatus.CONFLICT, "The employee cancelled this request.");
        }
        overTimeRequestRepository.initializeApprovers(overtimeRequestIds);
        overTimeRequestRepository.initializeManagerApprovals(overtimeRequestIds);

        // ── Q4: Single batch query for all manager relationships ──
        Set<Long> allUserIds = overtimeRequests.stream()
                .map(ot -> ot.getUser().getId())
                .collect(Collectors.toSet());

        Map<String, ManageUser> managerCache = new HashMap<>();
        for (ManageUser mu : manageUseRepository.findByUserIdIn(allUserIds)) {
            managerCache.put(mu.getUser().getId() + "_" + mu.getManager().getId(), mu);
        }

        // ── Q5: Resolve managed user entity once (not per-request) ──
        boolean isHrAdmin = loggedInUser.getRoles().contains(Role.HR_ADMIN);
        User managedUser = userRepository.findById(loggedInUser.getId())
                .orElseThrow(() -> new NotFoundExceptionClass("User not found: " + loggedInUser.getId()));

        Map<Overtime, Set<Long>> overtimeNotificationMap = new LinkedHashMap<>();

        for (Overtime overtimeRequest : overtimeRequests) {

            boolean isAuthorizedApprover = false;
            Integer currentManagerLevel = null;

            if (isHrAdmin) {
                isAuthorizedApprover = true;
            } else {
                if (overtimeRequest.getApprover() != null) {
                    for (User approver : overtimeRequest.getApprover()) {

                        if (!approver.getId().equals(loggedInUser.getId())) {
                            continue;
                        }

                        isAuthorizedApprover = true;

                        String cacheKey = overtimeRequest.getUser().getId() + "_" + loggedInUser.getId();
                        ManageUser currentManageUser = managerCache.get(cacheKey);
                        if (currentManageUser == null) {
                            throw new ForbiddenException("You are not a manager of this user.");
                        }

                        currentManagerLevel = currentManageUser.getManagerLevel();

                        if (overtimeRequest.getManagerApprovals() != null
                                && !overtimeRequest.getManagerApprovals().isEmpty()) {
                            boolean alreadyActed = overtimeRequest.getManagerApprovals().entrySet().stream()
                                    .anyMatch(entry -> entry.getKey().getId().equals(loggedInUser.getId()));
                            if (alreadyActed) {
                                throw new ForbiddenException(
                                        "You have already approved or rejected this overtime request. Cannot change your decision.");
                            }
                        }

                        if (overtimeRequest.getManagerApprovals() != null
                                && !overtimeRequest.getManagerApprovals().isEmpty()) {
                            Long overtimeUserId = overtimeRequest.getUser().getId();

                            Map<Long, Integer> managerLevelCache = new HashMap<>();
                            if (overtimeRequest.getApprover() != null) {
                                for (User approverUser : overtimeRequest.getApprover()) {
                                    ManageUser mu = managerCache.get(overtimeUserId + "_" + approverUser.getId());
                                    if (mu != null) {
                                        managerLevelCache.put(approverUser.getId(), mu.getManagerLevel());
                                    }
                                }
                            }
                            for (User manager : overtimeRequest.getManagerApprovals().keySet()) {
                                ManageUser mu = managerCache.get(overtimeUserId + "_" + manager.getId());
                                if (mu != null) {
                                    managerLevelCache.put(manager.getId(), mu.getManagerLevel());
                                }
                            }

                            Integer finalCurrentManagerLevel = currentManagerLevel;
                            boolean lowerLevelRejected = overtimeRequest.getManagerApprovals().entrySet().stream()
                                    .anyMatch(entry -> {
                                        if (entry.getValue() == OverTimeStatus.REJECTED) {
                                            Integer rejectingLevel = managerLevelCache.get(entry.getKey().getId());
                                            return rejectingLevel != null && rejectingLevel < finalCurrentManagerLevel;
                                        }
                                        return false;
                                    });

                            if (lowerLevelRejected) {
                                throw new ForbiddenException(
                                        "Cannot approve: A lower-level manager has already rejected this request.");
                            }

                            Map<Integer, List<User>> approversByLevel = new HashMap<>();
                            if (overtimeRequest.getApprover() != null) {
                                for (User approverUser : overtimeRequest.getApprover()) {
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

                                long approvedCount = overtimeRequest.getManagerApprovals().entrySet().stream()
                                        .filter(entry -> {
                                            if (entry.getValue() == OverTimeStatus.ACCEPTED) {
                                                Integer approverLevel = managerLevelCache.get(entry.getKey().getId());
                                                return approverLevel != null && approverLevel == checkLevel;
                                            }
                                            return false;
                                        })
                                        .count();

                                boolean levelRejected = overtimeRequest.getManagerApprovals().entrySet().stream()
                                        .anyMatch(entry -> {
                                            if (entry.getValue() == OverTimeStatus.REJECTED) {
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
                        "User is not authorized to update this overtime request.");
            }

            Set<Long> approverIds = (overtimeRequest.getApprover() != null)
                    ? overtimeRequest.getApprover().stream()
                            .map(User::getId)
                            .collect(Collectors.toSet())
                    : new HashSet<>();

            if (isHrAdmin && !approverIds.contains(loggedInUser.getId())) {
                approverIds.add(loggedInUser.getId());
            }

            if (overtimeRequest.getManagerApprovals() == null) {
                overtimeRequest.setManagerApprovals(new HashMap<>());
            }

            User existingManagerKey = overtimeRequest.getManagerApprovals().keySet().stream()
                    .filter(u -> u.getId().equals(loggedInUser.getId()))
                    .findFirst()
                    .orElse(null);

            if (existingManagerKey != null) {
                overtimeRequest.getManagerApprovals().put(existingManagerKey, overTimeStatus);
            } else {
                overtimeRequest.getManagerApprovals().put(managedUser, overTimeStatus);
            }

            if (isHrAdmin) {
                if (overTimeStatus == OverTimeStatus.ACCEPTED) {
                    overtimeRequest.setStatus(OverTimeStatus.ACCEPTED);
                    overtimeRequest.setApprovedDate(LocalDate.now());
                } else if (overTimeStatus == OverTimeStatus.REJECTED) {
                    overtimeRequest.setStatus(OverTimeStatus.REJECTED);
                    overtimeRequest.setRejectedDate(LocalDate.now());
                }
                overtimeRequest.setLastUpdatedDate(LocalDateTime.now());
            } else {
                Integer highestManagerLevel = null;
                if (overtimeRequest.getApprover() != null && !overtimeRequest.getApprover().isEmpty()) {
                    Long overtimeUserId = overtimeRequest.getUser().getId();
                    highestManagerLevel = overtimeRequest.getApprover().stream()
                            .map(approver -> {
                                ManageUser mu = managerCache.get(overtimeUserId + "_" + approver.getId());
                                return mu != null ? mu.getManagerLevel() : null;
                            })
                            .filter(Objects::nonNull)
                            .max(Integer::compareTo)
                            .orElse(null);
                }

                boolean anyApproverRejected = overtimeRequest.getManagerApprovals().entrySet().stream()
                        .anyMatch(e -> e.getValue() == OverTimeStatus.REJECTED
                                && approverIds.contains(e.getKey().getId()));

                if (anyApproverRejected) {
                    overtimeRequest.setStatus(OverTimeStatus.REJECTED);
                    overtimeRequest.setRejectedDate(LocalDate.now());
                } else if (overTimeStatus == OverTimeStatus.ACCEPTED && currentManagerLevel != null
                        && highestManagerLevel != null) {
                    if (currentManagerLevel.equals(highestManagerLevel)) {
                        overtimeRequest.setStatus(OverTimeStatus.ACCEPTED);
                        overtimeRequest.setApprovedDate(LocalDate.now());
                    } else {
                        overtimeRequest.setStatus(OverTimeStatus.PENDING);
                    }
                } else if (overTimeStatus == OverTimeStatus.REJECTED) {
                    overtimeRequest.setStatus(OverTimeStatus.REJECTED);
                    overtimeRequest.setRejectedDate(LocalDate.now());
                }

                overtimeRequest.setLastUpdatedDate(LocalDateTime.now());
            }

            if (overtimeRequest.getStatus() == OverTimeStatus.ACCEPTED) {
                try {
                    overtimeBalanceService.addApprovedOvertime(overtimeRequest.getUser(), overtimeRequest.getOvertimeDate(),
                            overtimeRequest.getStartTime(), overtimeRequest.getEndTime());
                } catch (Exception e) {
                    log.warn("Failed to sync overtime to overtime_balance: {}", e.getMessage());
                }
            }

            if (overtimeRequest.getStatus() == OverTimeStatus.ACCEPTED || overtimeRequest.getStatus() == OverTimeStatus.REJECTED) {
                overtimeNotificationMap.put(overtimeRequest, new HashSet<>(approverIds));
            }
        }

        // ── Batch persist: 1 query instead of N ──
        overTimeRequestRepository.saveAll(overtimeRequests);

        // ── Notification: batch-fetch tokens once, then send per-OT with correct conditional logic ──
        if (!overtimeNotificationMap.isEmpty()) {
            Set<Long> receiverUserIds = overtimeNotificationMap.keySet().stream()
                    .map(ot -> ot.getUser().getId())
                    .collect(Collectors.toSet());
            Map<Long, List<String>> tokensByUserId = new HashMap<>();
            for (NotificationModel nm : notificationRepository.findByUserIdIn(receiverUserIds)) {
                if (nm.getDeviceToken() != null) {
                    tokensByUserId.computeIfAbsent(nm.getUserId(), k -> new ArrayList<>())
                            .add(nm.getDeviceToken());
                }
            }

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy");

            for (Map.Entry<Overtime, Set<Long>> notifEntry : overtimeNotificationMap.entrySet()) {
                Overtime overtime = notifEntry.getKey();
                Set<Long> approverIds = notifEntry.getValue();

                String requestDate = overtime.getRequestDate().format(formatter);

                UserNotification userNotification = new UserNotification();
                String overtimeType = overtime.getOverTimeType().toString();
                userNotification.setType(overtimeType);
                userNotification.setTitle("Your Overtime");
                userNotification.setDuration(overtime.getDuration());
                userNotification.setStartDate(overtime.getRequestDate());
                userNotification.setEndDate(overtime.getOvertimeDate());
                userNotification.setRequestId(overtime.getId());
                userNotification.setContent("Your request overtime for " + overtime.getDuration() + " hours on "
                        + requestDate + "." + "\nReason is " + overtime.getReason());
                userNotification.setSender(loggedInUser);
                userNotification.setStatus(String.valueOf(overtime.getStatus()));
                userNotification.setCreatedDate(LocalDateTime.now());
                UserNotification savedUserNotification = notificationService.savedUserNotification(userNotification);

                User currentUser = overtime.getUser();
                UserNotificationReceiver userNotificationReceiver = new UserNotificationReceiver();
                userNotificationReceiver.setNotification(savedUserNotification);
                userNotificationReceiver.setReceiver(currentUser);
                userNotificationReceiver.setStatus(String.valueOf(overtime.getStatus()));
                userNotificationReceiver.setCreatedDate(LocalDateTime.now());
                userNotificationReceiver.setUpdatedDate(LocalDateTime.now());
                userNotificationReceiverRepository.save(userNotificationReceiver);

                List<String> token = tokensByUserId.getOrDefault(currentUser.getId(), new ArrayList<>());

                List<UserNotificationReceiver> listUserRec = new ArrayList<>();
                listUserRec.add(userNotificationReceiver);
                savedUserNotification.setReceivers(listUserRec);

                String pushBody = "Your request overtime for " + overtime.getDuration() + " hours on " + requestDate
                        + "." + " was " + overtime.getStatus().name().toLowerCase();
                boolean shouldSendPush;
                if (isHrAdmin || overTimeStatus.equals(OverTimeStatus.REJECTED) || approverIds.size() == 1) {
                    shouldSendPush = true;
                } else {
                    long approvalsFromApprovers = overtime.getManagerApprovals().entrySet().stream()
                            .filter(e -> e.getValue() == OverTimeStatus.ACCEPTED
                                    && approverIds.contains(e.getKey().getId()))
                            .count();
                    shouldSendPush = approvalsFromApprovers == approverIds.size() && approverIds.size() > 0;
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

    public Overtime updateOverTimeStatus(Long overTimeRequestId, Long userId, OverTimeStatus overTimeStatus) {
        Optional<Overtime> optionalOvertimeRequest = overTimeRequestRepository.findByIdAndUser_Id(overTimeRequestId,
                userId);
        if (optionalOvertimeRequest.isPresent()) {
            Overtime overtimeRequest = optionalOvertimeRequest.get();
            currentCompany.requireOwn(overtimeRequest.getUser());
            User loggedInUser = userService.getLoggedInUser();

            // Check if the logged-in user is in the approver list
            boolean isAuthorized = overtimeRequest.getApprover() != null &&
                    overtimeRequest.getApprover().stream()
                            .anyMatch(approver -> approver.getId().equals(loggedInUser.getId()));

            if (!isAuthorized) {
                throw new ForbiddenException(
                        "User is not authorized to update this overtime request. Only approvers assigned to this request can update it.");
            }

            // Get approver IDs from the approver list (not from manager hierarchy)
            Set<Long> approverIds = overtimeRequest.getApprover().stream()
                    .map(User::getId)
                    .collect(Collectors.toSet());

            // Validate that manager can only approve/reject, not set to REQUEST
            if (overTimeStatus == OverTimeStatus.REQUEST || overTimeStatus == OverTimeStatus.CANCELLED) {
                throw new IllegalArgumentException("Managers cannot set status to REQUEST. Use ACCEPTED or REJECTED.");
            }

            overtimeRequest.getManagerApprovals().put(loggedInUser, overTimeStatus);

            // Find the manager who rejected the request
            User rejectingManager = overtimeRequest.getManagerApprovals().entrySet().stream()
                    .filter(entry -> entry.getValue() == OverTimeStatus.REJECTED)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);

            // Handle status transitions from REJECTED state
            if (overtimeRequest.getStatus() == OverTimeStatus.REJECTED) {
                if (overTimeStatus == OverTimeStatus.ACCEPTED && rejectingManager != null
                        && !loggedInUser.equals(rejectingManager)) {
                    throw new InternalServerErrorException(
                            "This overtime request has already been rejected by managerId: "
                                    + rejectingManager.getId());
                }
                // Allow the rejecting manager to change their mind and accept
                if (overtimeRequest.getStatus() == OverTimeStatus.REJECTED && loggedInUser.equals(rejectingManager)
                        && overTimeStatus == OverTimeStatus.ACCEPTED) {
                    overtimeRequest.getManagerApprovals().put(loggedInUser, OverTimeStatus.ACCEPTED);
                }
            }

            // Single-approver shortcut: REQUEST -> ACCEPTED/REJECTED directly
            if (approverIds.size() == 1) {
                if (overTimeStatus == OverTimeStatus.ACCEPTED) {
                    overtimeRequest.setStatus(OverTimeStatus.ACCEPTED);
                    overtimeRequest.setApprovedDate(LocalDate.now());
                } else if (overTimeStatus == OverTimeStatus.REJECTED) {
                    overtimeRequest.setStatus(OverTimeStatus.REJECTED);
                    overtimeRequest.setRejectedDate(LocalDate.now());
                }
                overtimeRequest.setLastUpdatedDate(LocalDateTime.now());
            } else {
                // Multiple approvers: Handle status transitions
                // Any approver rejection immediately rejects (REQUEST -> REJECTED or PENDING ->
                // REJECTED)
                boolean anyApproverRejected = overtimeRequest.getManagerApprovals().entrySet().stream()
                        .anyMatch(e -> e.getValue() == OverTimeStatus.REJECTED
                                && approverIds.contains(e.getKey().getId()));
                if (anyApproverRejected) {
                    overtimeRequest.setStatus(OverTimeStatus.REJECTED);
                    overtimeRequest.setRejectedDate(LocalDate.now());
                } else {
                    // Count approvals from approvers
                    long approvalsFromApprovers = overtimeRequest.getManagerApprovals().entrySet().stream()
                            .filter(e -> e.getValue() == OverTimeStatus.ACCEPTED
                                    && approverIds.contains(e.getKey().getId()))
                            .count();

                    if (approvalsFromApprovers == approverIds.size() && approverIds.size() > 0) {
                        // All approvers have approved: REQUEST -> ACCEPTED or PENDING -> ACCEPTED
                        overtimeRequest.setStatus(OverTimeStatus.ACCEPTED);
                        overtimeRequest.setApprovedDate(LocalDate.now());
                    } else if (approvalsFromApprovers > 0) {
                        // At least one approval but not all: REQUEST -> PENDING or keep PENDING
                        overtimeRequest.setStatus(OverTimeStatus.PENDING);
                    } else {
                        // No approvals yet, but also no rejections: Keep current status (REQUEST or
                        // PENDING)
                        // If it's REQUEST, it stays REQUEST until first approval
                        if (overtimeRequest.getStatus() == OverTimeStatus.REQUEST) {
                            overtimeRequest.setStatus(OverTimeStatus.REQUEST);
                        } else {
                            overtimeRequest.setStatus(OverTimeStatus.PENDING);
                        }
                    }
                }
            }

            overtimeRequest.setLastUpdatedDate(LocalDateTime.now());
            Overtime overtime = overTimeRequestRepository.save(overtimeRequest);

            // Only send email and save notification when final status is APPROVED or
            // REJECTED (not PENDING)
            if (overtime.getStatus() == OverTimeStatus.ACCEPTED || overtime.getStatus() == OverTimeStatus.REJECTED) {
                if (overtime.getStatus() == OverTimeStatus.ACCEPTED) {
                    try {
                        overtimeBalanceService.addApprovedOvertime(overtime.getUser(), overtime.getOvertimeDate(),
                                overtime.getStartTime(), overtime.getEndTime());
                    } catch (Exception e) {
                        log.warn("Failed to sync overtime to overtime_balance: {}", e.getMessage());
                    }
                }

                UserNotification userNotification = new UserNotification();
                String overtimeType = overtime.getOverTimeType().toString();

                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MM yyyy");
                String requestDate = overtime.getRequestDate().format(formatter);
                // String durationString = overtime.getDuration();
                // Double durationInHours = parseDurationToDouble(durationString);
                //// Set the duration as Double in userNotification
                // userNotification.setDuration(durationInHours);
                userNotification.setType(overtimeType);
                userNotification.setTitle("Your Overtime");
                userNotification.setDuration(overtime.getDuration());
                userNotification.setStartDate(overtime.getRequestDate());
                userNotification.setEndDate(overtime.getOvertimeDate());
                userNotification.setRequestId(overtime.getId());
                userNotification.setContent("Your request overtime for " + overtime.getDuration() + " hours on "
                        + requestDate + "." + "\nReason is " + overtime.getReason());
                userNotification.setSender(userService.getLoggedInUser());
                userNotification.setStatus(String.valueOf(overtime.getStatus()));
                userNotification.setCreatedDate(LocalDateTime.now());
                UserNotification savedUserNotification = notificationService.savedUserNotification(userNotification);
                List<UserNotificationReceiver> listUserRec = new ArrayList<>();
                List<String> token = new ArrayList<>();
                User currentUser = userRepository.findById(userId)
                        .orElseThrow(() -> new NotFoundExceptionClass("UserId not found"));
                // for (User receiver : updatedLeave.getApprover()) {
                UserNotificationReceiver userNotificationReceiver = new UserNotificationReceiver();
                userNotificationReceiver.setNotification(savedUserNotification);
                userNotificationReceiver.setReceiver(currentUser);
                userNotificationReceiver.setStatus(String.valueOf(overtime.getStatus()));
                userNotificationReceiver.setCreatedDate(LocalDateTime.now());
                userNotificationReceiver.setUpdatedDate(LocalDateTime.now());
                // save receiver
                UserNotificationReceiver userNotificationReceiver1 = userNotificationReceiverRepository
                        .save(userNotificationReceiver);
                // find receiver by id
                List<NotificationModel> notificationModels = notificationRepository
                        .findByUserId(userNotificationReceiver1.getReceiver().getId());
                if (notificationModels != null && !notificationModels.isEmpty()) {
                    for (NotificationModel notificationModel : notificationModels) {
                        if (notificationModel.getDeviceToken() != null) {
                            token.add(notificationModel.getDeviceToken());
                            System.out.println("Device Token: " + notificationModel.getDeviceToken());
                        }
                    }
                } else {
                    System.out.println("No NotificationModel or Device Token found for user: "
                            + userNotificationReceiver.getReceiver().getId());
                }

                listUserRec.add(userNotificationReceiver);
                // }
                // Update savedUserNotification with receivers
                savedUserNotification.setReceivers(listUserRec);
                notificationService.savedUserNotification(savedUserNotification);

                // push notification
                String pushBody = "Your request overtime for " + overtime.getDuration() + " hours on " + requestDate
                        + "." + " was " + overtime.getStatus().name().toLowerCase();
                if (overTimeStatus.equals(OverTimeStatus.REJECTED)) {

                    if (!token.isEmpty()) {
                        NotificationRequest notificationRequest = new NotificationRequest();
                        notificationRequest.setTitle(userNotification.getTitle());
                        notificationRequest.setBody(pushBody);
                        notificationRequest.setImage(loggedInUser.getProfilePhoto());
                        notificationRequest.setToken(token);
                        notificationService.pushNotification(notificationRequest);
                    } else {
                        System.out.println("No valid device tokens available for notification.");
                    }
                    try {
                        WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                        webPushRequest.setTitle(userNotification.getTitle());
                        webPushRequest.setBody(pushBody);
                        webPushRequest.setImage(loggedInUser.getProfilePhoto());
                        webPushRequest.setUserIds(List.of(currentUser.getId()));
                        notificationService.sendWebPushNotification(webPushRequest);
                    } catch (Exception e) {
                        log.warn("Web push notification failed for overtime update: {}", e.getMessage());
                    }
                } else {
                    if (approverIds.size() == 1) {
                        if (!token.isEmpty()) {
                            NotificationRequest notificationRequest = new NotificationRequest();
                            notificationRequest.setTitle(userNotification.getTitle());
                            notificationRequest.setBody(pushBody);
                            notificationRequest.setImage(loggedInUser.getProfilePhoto());
                            notificationRequest.setToken(token);
                            notificationService.pushNotification(notificationRequest);
                        } else {
                            System.out.println("No valid device tokens available for notification.");
                        }
                        try {
                            WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                            webPushRequest.setTitle(userNotification.getTitle());
                            webPushRequest.setBody(pushBody);
                            webPushRequest.setImage(loggedInUser.getProfilePhoto());
                            webPushRequest.setUserIds(List.of(currentUser.getId()));
                            notificationService.sendWebPushNotification(webPushRequest);
                        } catch (Exception e) {
                            log.warn("Web push notification failed for overtime update: {}", e.getMessage());
                        }
                    } else {
                        long approvalsFromApprovers = overtime.getManagerApprovals().entrySet().stream()
                                .filter(e -> e.getValue() == OverTimeStatus.ACCEPTED
                                        && approverIds.contains(e.getKey().getId()))
                                .count();
                        if (approvalsFromApprovers == approverIds.size() && approverIds.size() > 0) {
                            if (!token.isEmpty()) {
                                NotificationRequest notificationRequest = new NotificationRequest();
                                notificationRequest.setTitle(userNotification.getTitle());
                                notificationRequest.setBody(pushBody);
                                notificationRequest.setImage(loggedInUser.getProfilePhoto());
                                notificationRequest.setToken(token);
                                notificationService.pushNotification(notificationRequest);
                            } else {
                                System.out.println("No valid device tokens available for notification.");
                            }
                            try {
                                WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                                webPushRequest.setTitle(userNotification.getTitle());
                                webPushRequest.setBody(pushBody);
                                webPushRequest.setImage(loggedInUser.getProfilePhoto());
                                webPushRequest.setUserIds(List.of(currentUser.getId()));
                                notificationService.sendWebPushNotification(webPushRequest);
                            } catch (Exception e) {
                                log.warn("Web push notification failed for overtime update: {}", e.getMessage());
                            }
                        }
                    }
                }
            }
            return overtime;

        } else {
            throw new NotFoundExceptionClass(
                    "Overtime request not found with ID: " + overTimeRequestId + "and useId" + userId);

        }
    }

    public boolean updateOvertimeStatus(Long[] otIds, String otStatus) {
        User loggedInUser = userService.getLoggedInUser();
        System.out.println("Role : " + loggedInUser.getRoles().contains(Role.HR_ADMIN));

        // Every request must exist and belong to the signed-in user's company
        if (otIds == null || otIds.length == 0) {
            throw new NotFoundExceptionClass("Overtime request id(s) not found");
        }
        List<Overtime> toCheck = overTimeRequestRepository.findAllByIdWithUser(List.of(otIds));
        if (toCheck.size() != new HashSet<>(List.of(otIds)).size()) {
            throw new AuthException(HttpStatus.NOT_FOUND, "Not found.");
        }
        toCheck.forEach(ot -> currentCompany.requireOwn(ot.getUser()));

        // update status to accepted or rejected wit
        overTimeRequestRepository.updateOvertimeStatus(
                otStatus,
                otIds,
                loggedInUser.getId(),
                loggedInUser.getLoginId(),
                loggedInUser.getRoles().contains(Role.HR_ADMIN));

        List<Overtime> overtimeRequests = overTimeRequestRepository.findAllById(List.of(otIds));

        // Sync approved overtime requests to overtime_balance
        OverTimeStatus overTimeStatus = OverTimeStatus.valueOf(otStatus);
        if (overTimeStatus == OverTimeStatus.ACCEPTED) {
            for (Overtime overtime : overtimeRequests) {
                try {
                    overtimeBalanceService.addApprovedOvertime(
                            overtime.getUser(),
                            overtime.getOvertimeDate(),
                            overtime.getStartTime(),
                            overtime.getEndTime());
                } catch (Exception e) {
                    log.warn("Failed to sync overtime to overtime_balance for request ID {}: {}",
                            overtime.getId(), e.getMessage());
                }
            }
        }

        serviceAsync.sendBulkNotificationAsync(
                overtimeRequests,
                loggedInUser,
                loggedInUser.getRoles().contains(Role.HR_ADMIN));

        return true;
    }
}
