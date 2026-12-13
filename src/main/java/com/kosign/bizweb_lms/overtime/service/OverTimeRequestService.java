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

@Slf4j
@Service
@RequiredArgsConstructor
public class OverTimeRequestService {
    private final OvertimeRules overtimeRules;
    private final OvertimeApprovalService overtimeApprovalService;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final org.springframework.beans.factory.ObjectProvider<JobTypeService> jobTypes;
    private final UserService userService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final FindLevelManager findLevelManager;
    private final OvertimeHistoryRepository overtimeHistoryRepository;
    private final OvertimeBalanceService overtimeBalanceService;
    private final CurrentCompany currentCompany;

    @Transactional
    public OverTimeResponseDto requestOverTime(OverTimeRequestDTO request) {
        User user = userService.getLoggedInUser();

        if (request.getRequestDate() == null) {
            throw new NullPointerExceptionClass("RequestDate can not be null or blank");
        }
        if (request.getOvertimeDate() == null) {
            throw new NullPointerExceptionClass("OverTimeDate can not be null or blank");
        }
        if (request.getReason() == null || request.getReason().isEmpty() || request.getReason().isBlank()) {
            throw new NullPointerExceptionClass("Reason can not be null or blank");
        }
        if (request.getOverTimeType() == null) {
            throw new NullPointerExceptionClass("Type of overtime can not be null or blank");
        }
        if (request.getStartTime() == null) {
            throw new NullPointerExceptionClass("Start time cannot be null or blank.");
        }
        if (request.getEndTime() == null) {
            throw new NullPointerExceptionClass("End time cannot be null or blank.");
        }

        com.kosign.bizweb_lms.overtime.model.CompanyJobType userJobType = jobTypes.getObject().of(user);
        // The month's own limit when HR started the month, else the job type's limit.
        double totalOverTimePerMonth = overtimeRules.overtimeBalanceLimit(user, request.getOvertimeDate())
                .orElse(userJobType.getMonthlyLimitHours());
        overtimeRules.requireInsidePeriod(user, request.getOvertimeDate());

        // usage of the month the overtime is in (not the month it is requested in)
        LocalDate firstDayOfMonth = YearMonth.from(request.getOvertimeDate()).atDay(1);
        LocalDate lastDayOfMonth = YearMonth.from(request.getOvertimeDate()).atEndOfMonth();
        Integer totalMinutesThisMonth = overTimeRequestRepository.countOTApprovedDuration(user.getId(), firstDayOfMonth,
                lastDayOfMonth);
        if (totalMinutesThisMonth == null) {
            totalMinutesThisMonth = 0;
        }
        int overtimeHourCount = (totalMinutesThisMonth + 59) / 60;

        if (overtimeHourCount >= totalOverTimePerMonth) {
            throw new IllegalArgumentException(String.format(
                    "Cannot request overtime: Monthly overtime limit reached. Limit: %s hours/month for %s",
                    OvertimeRules.fmtHours(totalOverTimePerMonth), userJobType.getName()));
        }

        Optional<Overtime> existingOvertime = overTimeRequestRepository.findByUserAndOvertimeDateAndStatusNot(user,
                request.getOvertimeDate(), OverTimeStatus.REJECTED);
        if (existingOvertime.isPresent()) {
            throw new IllegalArgumentException("Duplicate overtime request for the same request date.");
        }

        // ── Q1: Load holidays once (reused across all type checks) ──
        String orgId = OvertimeRules.orgIdOf(user);
        Set<String> holidayDates = overtimeRules.loadHolidayDates(orgId);

        Overtime overtimeRequest = new Overtime();
        overtimeRequest.setUser(user);
        overtimeRequest.setRequestDate(request.getRequestDate());
        overtimeRequest.setOvertimeDate(request.getOvertimeDate());
        overtimeRequest.setReason(request.getReason());
        overtimeRequest.setOverTimeType(request.getOverTimeType());
        switch (request.getOverTimeType()) {
            case WEEK_DAY:
                if (overtimeRules.isWeekend(request.getOvertimeDate()) || overtimeRules.isHoliday(request.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEK DAY only allows weekdays (not weekends or holidays).");
                }
                break;

            case WEEKEND:
                if (!overtimeRules.isWeekend(request.getOvertimeDate()) || overtimeRules.isHoliday(request.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEKEND only allows weekends (not weekdays or holidays).");
                }
                break;

            case HOLIDAY:
                if (!overtimeRules.isHoliday(request.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException("OvertimeType HOLIDAY only allows holidays.");
                }
                break;

            default:
                throw new InternalServerErrorException("Invalid OvertimeType provided.");
        }

        LocalTime startTime = LocalTime.of(
                request.getStartTime().getHour(),
                request.getStartTime().getMinute());

        LocalTime endTime = LocalTime.of(
                request.getEndTime().getHour(),
                request.getEndTime().getMinute());
        if (startTime.equals(LocalTime.of(0, 0))) {
            throw new NullPointerExceptionClass("Start time cannot be default or blank.");
        }
        overtimeRequest.setStartTime(startTime);
        if (endTime.equals(LocalTime.of(0, 0))) {
            throw new NullPointerExceptionClass("End time cannot be default or blank.");
        }
        if (startTime.isAfter(endTime)) {
            throw new InternalServerErrorException("Start time must be before end time.");
        }

        HourSet workHour = user.getDefault_work_hour();

        if (request.getOverTimeType().equals(WEEK_DAY)
                && !startTime.isAfter(LocalTime.parse(workHour.getEndWorkTime()))) {
            throw new InternalServerErrorException("Start time must be after end work time.");
        }
        if (request.getOverTimeType().equals(WEEK_DAY)
                && !endTime.isAfter(LocalTime.parse(workHour.getEndWorkTime()))) {
            throw new InternalServerErrorException("End time must be after end work time.");
        }

        overtimeRequest.setEndTime(endTime);
        overtimeRequest.setStatus(OverTimeStatus.REQUEST);

        List<ManagerDto> managerDtos = findLevelManager.getApprovers(user, com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType.OVERTIME);
        if (managerDtos == null) {
            managerDtos = Collections.emptyList();
        }

        if (request.getApproverLoginId() != null && !request.getApproverLoginId().isEmpty()) {
            if (managerDtos.isEmpty()) {
                throw new NullPointerExceptionClass(
                        "You have no approver in the system. Please contact your admin to assign a manager.");
            }
            // Only approvers of the requester's company (login IDs can repeat across companies)
            List<User> approver = userRepository.findAllByLoginIdIn(request.getApproverLoginId()).stream()
                    .filter(a -> orgId != null && orgId.equals(OvertimeRules.orgIdOf(a)))
                    .toList();
            if (approver.size() != request.getApproverLoginId().size()) {
                throw new NotFoundExceptionClass("Approver not found");
            }
            Set<String> managerLoginIds = managerDtos.stream()
                    .map(ManagerDto::getLoginId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            List<String> invalidApprovers = request.getApproverLoginId().stream()
                    .filter(id -> !managerLoginIds.contains(id))
                    .collect(Collectors.toList());
            if (!invalidApprovers.isEmpty()) {
                throw new ForbiddenException(
                        "Approvers are not in your manager hierarchy: " + invalidApprovers);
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
            overtimeRequest.setApprover(orderedApprovers);
        } else {
            if (managerDtos.isEmpty()) {
                throw new NullPointerExceptionClass(
                        "Approver is required, please contact your admin.");
            }
            overtimeApprovalService.setApproversFromManagerDtos(overtimeRequest, managerDtos);
        }

        if (request.getReferrerLoginIds() != null && !request.getReferrerLoginIds().isEmpty()) {
            User referrers = userRepository.findByLoginIdAndOrganization_Id(request.getReferrerLoginIds(), orgId)
                    .orElseThrow(() -> new NotFoundExceptionClass("Referrers not found"));
            overtimeRequest.setReferrers(referrers);
        } else {
            if (!user.getRoles().contains(Role.HR_ADMIN)) {
                // HR admin of the requester's own company only
                User referrer = overtimeRules.findCompanyHrUser(user.getOrganization());
                if (referrer != null) {
                    overtimeRequest.setReferrers(referrer);
                } else {
                    throw new NotFoundExceptionClass("Your company has no HR admin to send this to.");
                }
            } else {
                overtimeRequest.setReferrers(user);
            }
        }

        String duration = overtimeRules.calculateDuration(startTime, endTime);
        overtimeRequest.setDuration(duration);
        Duration calculatedDuration = Duration.between(startTime, endTime);

        long totalMinutes = calculatedDuration.toMinutes();
        overtimeRules.requireMinimum(user, totalMinutes);

        if (request.getOverTimeType() == WEEK_DAY) {
            overtimeRules.requireWeekdayLength(user, calculatedDuration, request.getReason());
        } else if (request.getOverTimeType() == WEEKEND || request.getOverTimeType() == HOLIDAY) {
            int maxWeekendHolidayHours = Math.min(userJobType.getWeekendMaxHours(), LEGAL_MAX_DAY_HOURS);
            if (calculatedDuration.toHours() > maxWeekendHolidayHours ||
                    (calculatedDuration.toHours() == maxWeekendHolidayHours
                            && calculatedDuration.toMinutesPart() > 0)) {
                throw new IllegalArgumentException(String.format(
                        "For %s, the duration cannot more than %d hours for %s.",
                        request.getOverTimeType(), maxWeekendHolidayHours,
                        userJobType.getName()));
            }
        }

        overtimeRequest.setCreatedDate(LocalDateTime.now());
        overtimeRequest.setLastUpdatedDate(overtimeRequest.getCreatedDate());

        Overtime saveOverTime = overTimeRequestRepository.save(overtimeRequest);

        UserNotification userNotification = new UserNotification();
        switch (saveOverTime.getOverTimeType().toString()) {
            case "WEEK_DAY":
                userNotification.setType("WEEK_DAY");
                userNotification.setTitle("Your Overtime");
                break;
            case "WEEKEND":
                userNotification.setTitle("Your Overtime");
                userNotification.setType("WEEKEND");
                break;
            default:
                userNotification.setTitle("Your Overtime");
                userNotification.setType("HOLIDAY");
                break;
        }
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy");
        String requestDate = saveOverTime.getRequestDate().format(formatter);
        userNotification.setContent("Your request overtime for " + saveOverTime.getDuration() + " hours on "
                + requestDate + "." + "\nReason is " + saveOverTime.getReason());
        userNotification.setSender(user);
        List<User> approvers = saveOverTime.getApprover();
        if (approvers == null || approvers.isEmpty()) {
            throw new IllegalArgumentException("Approver list cannot be null or empty.");
        }
        userNotification.setDuration(saveOverTime.getDuration());
        userNotification.setStartDate(saveOverTime.getRequestDate());
        userNotification.setEndDate(saveOverTime.getOvertimeDate());
        userNotification.setRequestId(saveOverTime.getId());
        userNotification.setStatus(saveOverTime.getStatus().toString());
        userNotification.setCreatedDate(LocalDateTime.now());

        // Build receivers in memory, save once via cascade
        List<UserNotificationReceiver> listUserRec = new ArrayList<>();
        for (User userRec : saveOverTime.getApprover()) {
            UserNotificationReceiver receiver = new UserNotificationReceiver();
            receiver.setNotification(userNotification);
            receiver.setReceiver(userRec);
            receiver.setStatus(saveOverTime.getStatus().toString());
            receiver.setCreatedDate(LocalDateTime.now());
            receiver.setUpdatedDate(LocalDateTime.now());
            listUserRec.add(receiver);
        }
        userNotification.setReceivers(listUserRec);

        // ── Single save: notification + receivers via cascade ──
        UserNotification savedUserNotification = notificationService.savedUserNotification(userNotification);

        // ── Q2: Batch load device tokens for all approvers (1 query instead of N) ──
        List<Long> approverUserIds = approvers.stream().map(User::getId).toList();
        List<String> token = notificationRepository.findByUserIdIn(approverUserIds).stream()
                .map(NotificationModel::getDeviceToken)
                .filter(Objects::nonNull)
                .toList();

        String pushBody = saveOverTime.getUser().getName() + " request overtime for " + saveOverTime.getDuration()
                + " hours on " + requestDate + "." + "\nReason is " + saveOverTime.getReason();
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
                log.warn("Firebase push notification failed for overtime request: {}", e.getMessage());
            }
            try {
                WebPushNotificationRequest webPushRequest = new WebPushNotificationRequest();
                webPushRequest.setTitle(pushTitle);
                webPushRequest.setBody(pushBody);
                webPushRequest.setImage(pushImage);
                webPushRequest.setUserIds(approverUserIds);
                notificationService.sendWebPushNotification(webPushRequest);
            } catch (Exception e) {
                log.warn("Web push notification failed for overtime request: {}", e.getMessage());
            }
        });

        return OvertimeResponses.convertToResponseDTO(saveOverTime);
    }

    public OverTimeResponseDto updateOverTimeInfo(Long overtimeRequestId, OvertimeRequestTime request) {
        User user = userService.getLoggedInUser();

        // Validate required fields first
        if (request.getStartTime() == null) {
            throw new NullPointerExceptionClass("Start time cannot be null.");
        }
        if (request.getEndTime() == null) {
            throw new NullPointerExceptionClass("End time cannot be null.");
        }
        if (request.getOverTimeType() == null) {
            throw new NullPointerExceptionClass("Type of overtime can not be null or blank");
        }

        // Only HR_ADMIN can update
        if (!user.getRoles().contains(Role.HR_ADMIN)) {
            throw new ForbiddenException("You don't have permission.");
        }

        // Retrieve overtime request
        Overtime overtimeRequest = overTimeRequestRepository.findById(overtimeRequestId)
                .orElseThrow(() -> new NotFoundExceptionClass("OverTime ID not found."));
        currentCompany.requireOwn(overtimeRequest.getUser());

        // Get the user from the overtime request to get correct JobType
        User overtimeUser = overtimeRequest.getUser();
        com.kosign.bizweb_lms.overtime.model.CompanyJobType userJobType = jobTypes.getObject().of(overtimeUser);
        Set<String> holidayDates = overtimeRules.loadHolidayDates(OvertimeRules.orgIdOf(overtimeUser));

        // Validate overtime type against overtime date (like in request method)
        switch (request.getOverTimeType()) {
            case WEEK_DAY:
                if (overtimeRules.isWeekend(overtimeRequest.getOvertimeDate()) || overtimeRules.isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEK DAY only allows weekdays (not weekends or holidays).");
                }
                break;

            case WEEKEND:
                if (!overtimeRules.isWeekend(overtimeRequest.getOvertimeDate()) || overtimeRules.isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEKEND only allows weekends (not weekdays or holidays).");
                }
                break;

            case HOLIDAY:
                if (!overtimeRules.isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException("OvertimeType HOLIDAY only allows holidays.");
                }
                break;

            default:
                throw new InternalServerErrorException("Invalid OvertimeType provided.");
        }

        // Convert TimeDTO → LocalTime
        LocalTime startTime = LocalTime.of(
                request.getStartTime().getHour(),
                request.getStartTime().getMinute());

        LocalTime endTime = LocalTime.of(
                request.getEndTime().getHour(),
                request.getEndTime().getMinute());

        // Validate times
        if (startTime.equals(LocalTime.of(0, 0))) {
            throw new NullPointerExceptionClass("Start time cannot be default or blank.");
        }
        if (endTime.equals(LocalTime.of(0, 0))) {
            throw new NullPointerExceptionClass("End time cannot be default or blank.");
        }
        if (startTime.isAfter(endTime)) {
            throw new InternalServerErrorException("Start time must be before end time.");
        }

        HourSet workHour = overtimeUser.getDefault_work_hour();

        if (request.getOverTimeType().equals(WEEK_DAY)
                && !startTime.isAfter(LocalTime.parse(workHour.getEndWorkTime()))) {
            throw new InternalServerErrorException("Start time must be after end work time.");
        }
        if (request.getOverTimeType().equals(WEEK_DAY)
                && !endTime.isAfter(LocalTime.parse(workHour.getEndWorkTime()))) {
            throw new InternalServerErrorException("End time must be after end work time.");
        }

        // Calculate duration for validation
        Duration calculatedDuration = Duration.between(startTime, endTime);

        // Policy: Overtime has to be 1-hour or above; 30-minute overtime is not deemed
        // as overtime
        long totalMinutes = calculatedDuration.toMinutes();
        overtimeRules.requireMinimum(overtimeUser, totalMinutes);

        // Validate duration based on overtime type (like in request method)
        if (request.getOverTimeType() == WEEK_DAY) {
            // Policy: Ministry of Labor limits to 2 hours per day normally
            // If more than 2 hours, must be exceptional and urgent (requires '**' in
            // reason)
            // Maximum calculation is 3 hours only

            overtimeRules.requireWeekdayLength(overtimeUser, calculatedDuration, overtimeRequest.getReason());
        } else if (request.getOverTimeType() == WEEKEND || request.getOverTimeType() == HOLIDAY) {
            // Weekend & holiday overtime maximum length comes from the person's job type
            int maxWeekendHolidayHours = Math.min(userJobType.getWeekendMaxHours(), LEGAL_MAX_DAY_HOURS);

            if (calculatedDuration.toHours() > maxWeekendHolidayHours ||
                    (calculatedDuration.toHours() == maxWeekendHolidayHours
                            && calculatedDuration.toMinutesPart() > 0)) {
                throw new IllegalArgumentException(String.format(
                        "For %s, the duration cannot more than %d hours for %s.",
                        request.getOverTimeType(), maxWeekendHolidayHours,
                        userJobType.getName()));
            }
        }

        // Update values
        overtimeRequest.setStartTime(startTime);
        overtimeRequest.setEndTime(endTime);
        overtimeRequest.setOverTimeType(request.getOverTimeType());

        // Recalculate duration
        String duration = overtimeRules.calculateDuration(startTime, endTime);
        overtimeRequest.setDuration(duration);

        // Save updated record
        Overtime saved = overTimeRequestRepository.save(overtimeRequest);

        // Convert entity → DTO
        return OvertimeResponses.convertToResponseDTO(saved);
    }

    /**
     * Sync approved overtime requests to overtime_balance for a user within a date
     * range.
     * This is useful for backfilling data when overtime requests were approved
     * before
     * the balance sync was implemented, or when sync failed.
     * 
     * @param user      The user whose overtime requests should be synced
     * @param startDate Start date (inclusive)
     * @param endDate   End date (inclusive)
     * @return Number of overtime requests synced
     */
    @Transactional
    public int syncApprovedOvertimeToBalance(User user, LocalDate startDate, LocalDate endDate) {
        currentCompany.requireOwn(user);
        List<Overtime> approvedRequests = overTimeRequestRepository.findAllByUserAndRequestDateBetween(
                user, startDate, endDate)
                .stream()
                .filter(o -> o.getStatus() == OverTimeStatus.ACCEPTED)
                .toList();

        int synced = 0;
        for (Overtime overtime : approvedRequests) {
            try {
                overtimeBalanceService.addApprovedOvertime(
                        overtime.getUser(),
                        overtime.getOvertimeDate(),
                        overtime.getStartTime(),
                        overtime.getEndTime());
                synced++;
            } catch (Exception e) {
                log.warn("Failed to sync overtime request ID {} to balance: {}", overtime.getId(), e.getMessage());
            }
        }
        log.info("Synced {} approved overtime requests to balance for user {} between {} and {}",
                synced, user.getLoginId(), startDate, endDate);
        return synced;
    }

    /** Cambodian Labour Law: a working day, overtime included, may not exceed 10 hours. */
    public static final int LEGAL_MAX_DAY_HOURS = 10;

    /**
     * An employee cancels their own overtime request before the final approval (REQUEST or PENDING).
     * It stays as CANCELLED with a history entry so it can be sent again; the approvers get a notification.
     */
    @Transactional
    public void cancelMyOvertime(Long overtimeId) {
        User me = userService.getLoggedInUser();
        if (me == null)
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        Overtime ot = overTimeRequestRepository.findById(overtimeId)
                .filter(o -> o.getUser() != null && o.getUser().getId().equals(me.getId()))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Overtime request not found."));
        OverTimeStatus before = ot.getStatus();
        if (before != OverTimeStatus.REQUEST && before != OverTimeStatus.PENDING)
            throw new AuthException(HttpStatus.CONFLICT, before == OverTimeStatus.CANCELLED
                    ? "This request is already cancelled." : "This request is already decided. Ask HR to change it.");
        ot.setStatus(OverTimeStatus.CANCELLED);
        ot.setLastUpdatedDate(LocalDateTime.now());
        overTimeRequestRepository.save(ot);

        OvertimeHistory h = new OvertimeHistory();
        h.setOvertimeRequest(ot);
        h.setPreviousStatus(before);
        h.setCurrentStatus(OverTimeStatus.CANCELLED);
        h.setModificationTimestamp(LocalDateTime.now());
        h.setModificationReason("Cancelled by the employee");
        h.setModifiedBy(me);
        overtimeHistoryRepository.save(h);

        if (ot.getApprover() == null || ot.getApprover().isEmpty()) return;
        UserNotification n = new UserNotification();
        n.setType(ot.getOverTimeType() != null ? ot.getOverTimeType().name() : "OVERTIME");
        n.setTitle("Overtime request cancelled");
        n.setContent(me.getName() + " cancelled their overtime request for "
                + ot.getOvertimeDate().format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy")) + ".");
        n.setDuration(ot.getDuration());
        n.setStartDate(ot.getOvertimeDate());
        n.setEndDate(ot.getOvertimeDate());
        n.setSender(me);
        n.setRequestId(ot.getId());
        n.setStatus(OverTimeStatus.CANCELLED.toString());
        n.setCreatedDate(LocalDateTime.now());
        List<UserNotificationReceiver> receivers = new java.util.ArrayList<>();
        for (User approver : ot.getApprover()) {
            UserNotificationReceiver r = new UserNotificationReceiver();
            r.setNotification(n);
            r.setReceiver(approver);
            r.setStatus(OverTimeStatus.CANCELLED.toString());
            r.setCreatedDate(LocalDateTime.now());
            r.setUpdatedDate(LocalDateTime.now());
            receivers.add(r);
        }
        n.setReceivers(receivers);
        notificationService.savedUserNotification(n);
    }

    /** HR deletes an overtime request of their own company (with its approvals and history). Others get 404. */
    @Transactional
    public void deleteOvertimeAsHr(Long overtimeId) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null)
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sign in first.");
        if (me.getRoles() == null || !me.getRoles().contains(com.kosign.bizweb_lms.employee.model.Role.HR_ADMIN))
            throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.FORBIDDEN, "Only HR admins can delete overtime requests.");
        String orgId = me.getOrganization().getId();
        Overtime ot = overTimeRequestRepository.findById(overtimeId)
                .filter(o -> o.getUser() != null && o.getUser().getOrganization() != null
                        && orgId.equals(o.getUser().getOrganization().getId()))
                .orElseThrow(() -> new com.kosign.bizweb_lms.common.exception.AuthException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Overtime request not found."));
        overtimeHistoryRepository.deleteAll(overtimeHistoryRepository.findByOvertimeRequest(ot));
        overTimeRequestRepository.delete(ot);
        overTimeRequestRepository.flush();
    }
}
