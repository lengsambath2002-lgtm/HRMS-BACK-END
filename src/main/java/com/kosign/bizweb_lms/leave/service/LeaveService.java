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
    private final LeaveRules leaveRules;
    private final LeaveApprovalService leaveApprovalService;
    private final LeaveResponses leaveResponses;
    private final LeaveRepository leaveRepository;
    private final UserRepository userRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final UserService userService;
    private final FindLevelManager findLevelManager;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final LeaveHistoryRepository leaveHistoryRepository;
    private final StorageService storageService;
    private final CompanySettings companySettings;
    private final com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository leaveBalanceRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.policy.service.CompanyRuleService> rules;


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
        Set<String> holidayDates = leaveRules.loadHolidayDates(orgId);

        leaveRules.validateNotWeekendOrHoliday(leaveRequestDTO.getStartDate(), "StartDate", holidayDates);
        leaveRules.validateNotWeekendOrHoliday(leaveRequestDTO.getEndDate(), "EndDate", holidayDates);

        LocalDate startDate = leaveRequestDTO.getStartDate();
        LocalDate endDate = leaveRequestDTO.getEndDate();

        double workdayFraction = leaveRules.calculateWorkdayFraction(startDate, endDate,
                leaveRequestDTO.getStartShift(), leaveRequestDTO.getEndShift(), holidayDates);

        // Leave policy of the company (Settings → Leave → Policy)
        if ("SICK_LEAVE".equals(leaveRequestDTO.getLeaveTypeId())) {
            double minDays = rules.getObject().num(orgId, "leave", "sickMinDays");
            if (workdayFraction < minDays) {
                throw new BadRequestException("Sick leave must be at least " + LeaveRules.days(minDays) + " days.");
            }
        }

        if ("SPECIAL_LEAVE".equals(leaveRequestDTO.getLeaveTypeId())) {
            double maxDays = rules.getObject().num(orgId, "leave", "specialMaxDays");
            if (workdayFraction > maxDays) {
                throw new BadRequestException("Special leave cannot be more than " + LeaveRules.days(maxDays) + " days.");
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
            leaveRules.checkEnoughDays(user, leaveType, startDate.getYear(), workdayFraction, orgId);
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
            List<User> approver = leaveRules.usersByLoginIdsInCompany(leaveRequestDTO.getApproverLoginId(), orgId);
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
            leaveApprovalService.setApproversFromManagerDtos(leave, managerDtos);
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

        return leaveResponses.convertToResponseDTO(savedLeave);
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
        Leave leave = leaveRules.leaveInCompany(leaveId, me.getOrganization().getId());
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
        Leave leave = leaveRules.leaveInCompany(leaveId, me.getOrganization().getId());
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
