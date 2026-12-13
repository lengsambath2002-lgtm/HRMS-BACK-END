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
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final org.springframework.beans.factory.ObjectProvider<JobTypeService> jobTypes;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.policy.service.CompanyRuleService> rules;
    private final UserService userService;
    private final UserRepository userRepository;
    private final ManageUseRepository manageUseRepository;
    private final EmailService emailService;
    private final DepartmentRepository departmentRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final ServiceAsync serviceAsync;
    private final FindLevelManager findLevelManager;
    private final OvertimeHistoryRepository overtimeHistoryRepository;
    private final StorageService storageService;
    private final OvertimeBalanceService overtimeBalanceService;
    private final CurrentCompany currentCompany;

    public boolean isWeekend(LocalDate date) {
        return date.getDayOfWeek().getValue() >= 6;
    }

    /** Public holidays of one company (holidays are per company). */
    private Set<String> loadHolidayDates(String orgId) {
        if (orgId == null) {
            return Collections.emptySet();
        }
        return publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId).stream()
                .map(Public_Holiday::getDate)
                .collect(Collectors.toSet());
    }

    private static String orgIdOf(User user) {
        return CompanySettings.orgOf(user);
    }

    /** An HR_ADMIN in the "HR" department of the given company (same rule as before, per company), or null. */
    private User findCompanyHrUser(Organization organization) {
        if (organization == null) {
            return null;
        }
        // An HR admin of the company, preferring one in a department named "HR"
        // (new companies only have a "General" department).
        return userRepository.findByOrganization(organization).stream()
                .filter(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .min(Comparator.comparing((User u) -> u.getDepartment() != null && "HR".equals(u.getDepartment().getName()) ? 0 : 1)
                        .thenComparing(User::getId))
                .orElse(null);
    }

    private boolean isHoliday(LocalDate date, Set<String> holidayDates) {
        return holidayDates.contains(date.toString());
    }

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
        double totalOverTimePerMonth = overtimeBalanceLimit(user, request.getOvertimeDate())
                .orElse(userJobType.getMonthlyLimitHours());
        requireInsidePeriod(user, request.getOvertimeDate());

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
                    fmtHours(totalOverTimePerMonth), userJobType.getName()));
        }

        Optional<Overtime> existingOvertime = overTimeRequestRepository.findByUserAndOvertimeDateAndStatusNot(user,
                request.getOvertimeDate(), OverTimeStatus.REJECTED);
        if (existingOvertime.isPresent()) {
            throw new IllegalArgumentException("Duplicate overtime request for the same request date.");
        }

        // ── Q1: Load holidays once (reused across all type checks) ──
        String orgId = orgIdOf(user);
        Set<String> holidayDates = loadHolidayDates(orgId);

        Overtime overtimeRequest = new Overtime();
        overtimeRequest.setUser(user);
        overtimeRequest.setRequestDate(request.getRequestDate());
        overtimeRequest.setOvertimeDate(request.getOvertimeDate());
        overtimeRequest.setReason(request.getReason());
        overtimeRequest.setOverTimeType(request.getOverTimeType());
        switch (request.getOverTimeType()) {
            case WEEK_DAY:
                if (isWeekend(request.getOvertimeDate()) || isHoliday(request.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEK DAY only allows weekdays (not weekends or holidays).");
                }
                break;

            case WEEKEND:
                if (!isWeekend(request.getOvertimeDate()) || isHoliday(request.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEKEND only allows weekends (not weekdays or holidays).");
                }
                break;

            case HOLIDAY:
                if (!isHoliday(request.getOvertimeDate(), holidayDates)) {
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
                    .filter(a -> orgId != null && orgId.equals(orgIdOf(a)))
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
            setApproversFromManagerDtos(overtimeRequest, managerDtos);
        }

        if (request.getReferrerLoginIds() != null && !request.getReferrerLoginIds().isEmpty()) {
            User referrers = userRepository.findByLoginIdAndOrganization_Id(request.getReferrerLoginIds(), orgId)
                    .orElseThrow(() -> new NotFoundExceptionClass("Referrers not found"));
            overtimeRequest.setReferrers(referrers);
        } else {
            if (!user.getRoles().contains(Role.HR_ADMIN)) {
                // HR admin of the requester's own company only
                User referrer = findCompanyHrUser(user.getOrganization());
                if (referrer != null) {
                    overtimeRequest.setReferrers(referrer);
                } else {
                    throw new NotFoundExceptionClass("Your company has no HR admin to send this to.");
                }
            } else {
                overtimeRequest.setReferrers(user);
            }
        }

        String duration = calculateDuration(startTime, endTime);
        overtimeRequest.setDuration(duration);
        Duration calculatedDuration = Duration.between(startTime, endTime);

        long totalMinutes = calculatedDuration.toMinutes();
        requireMinimum(user, totalMinutes);

        if (request.getOverTimeType() == WEEK_DAY) {
            requireWeekdayLength(user, calculatedDuration, request.getReason());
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

        return convertToResponseDTO(saveOverTime);
    }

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
        String requesterOrgId = overtimeRequest.getUser() != null ? orgIdOf(overtimeRequest.getUser()) : null;
        List<User> managers = userRepository.findAllByLoginIdIn(loginIds).stream()
                .filter(m -> requesterOrgId != null && requesterOrgId.equals(orgIdOf(m)))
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

    private Double parseDurationToDouble(String duration) {
        // Example: "4h30m" -> 4 hours, 30 minutes
        if (duration == null || duration.isEmpty()) {
            throw new IllegalArgumentException("Duration string cannot be null or empty");
        }

        try {
            // Extract hours and minutes using regex
            String[] parts = duration.split("[h,m]");
            int hours = Integer.parseInt(parts[0].trim());
            int minutes = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;

            // Convert to double (hours + fraction of an hour for minutes)
            return hours + (minutes / 60.0);
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            throw new IllegalArgumentException("Invalid duration format: " + duration, e);
        }
    }

    private int convertToHours(String overtimeHourCountStr) {
        String[] parts = overtimeHourCountStr.split(" ");
        int hours = Integer.parseInt(parts[0].replace("h", ""));
        int minutes = Integer.parseInt(parts[1].replace("m", ""));
        return hours + (minutes > 0 ? 1 : 0); // Round up if there are minutes
    }

    /**
     * Returns duration as "Xh Ym" (e.g. "1h 30m") for overtime request/response.
     */
    private String calculateDuration(LocalTime startTime, LocalTime endTime) {
        Duration duration = Duration.between(startTime, endTime);

        long hours = duration.toHours();
        long minutes = duration.toMinutes() % 60;

        return String.format("%dh %dm", hours, minutes);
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

    /**
     * Send email notification to managers/HR when user submits an overtime request.
     */
    private void sendOvertimeRequestEmail(Overtime overtimeRequest) {
        // Collect all recipients: approvers (managers) and HR
        Set<User> recipients = new HashSet<>();

        // Add approvers (managers)
        if (overtimeRequest.getApprover() != null && !overtimeRequest.getApprover().isEmpty()) {
            recipients.addAll(overtimeRequest.getApprover());
        }

        // Add HR users (only of the requester's company)
        try {
            String requesterOrgId = orgIdOf(overtimeRequest.getUser());
            // Get HR users with HR_ADMIN role
            List<User> hrUsers = userRepository.findAllByRoles(Role.HR_ADMIN).stream()
                    .filter(u -> requesterOrgId != null && requesterOrgId.equals(orgIdOf(u)))
                    .toList();
            recipients.addAll(hrUsers);

            // Also try to get HR from department
            User hrUser = findCompanyHrUser(overtimeRequest.getUser().getOrganization());
            if (hrUser != null) {
                recipients.add(hrUser);
            }
        } catch (Exception e) {
            log.warn("Failed to get HR users for email notification: {}", e.getMessage());
        }

        // If no recipients found, use test email
        if (recipients.isEmpty()) {
            log.warn("No recipients found for overtime request email. Using test email.");
            recipients.add(null); // Will use test email below
        }

        // Prepare email content
        String subject = "New Overtime Request - " + overtimeRequest.getUser().getFullName();
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy");
        String overtimeDate = overtimeRequest.getOvertimeDate().format(dateFormatter);
        String requestDate = overtimeRequest.getRequestDate().format(dateFormatter);

        String message = "Dear Manager/HR,\n\n" +
                "A new overtime request has been submitted and requires your review.\n\n" +
                "Employee: " + overtimeRequest.getUser().getFullName() + "\n" +
                "Request Date: " + requestDate + "\n" +
                "Overtime Date: " + overtimeDate + "\n" +
                "Start Time: " + overtimeRequest.getStartTime() + "\n" +
                "End Time: " + overtimeRequest.getEndTime() + "\n" +
                "Duration: " + overtimeRequest.getDuration() + "\n" +
                "Type: " + overtimeRequest.getOverTimeType() + "\n" +
                "Reason: " + overtimeRequest.getReason() + "\n\n" +
                "Status: " + overtimeRequest.getStatus() + "\n\n" +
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
                log.info("Sent overtime request email to: {}", email);
            } catch (Exception e) {
                log.error("Failed to send email to {}: {}", email, e.getMessage());
            }
        }
    }

    private void sendOvertimeApprovalEmail(Overtime overtimeRequest, OverTimeStatus overTimeStatus) {
        String email = (overtimeRequest.getUser().getEmail() != null && !overtimeRequest.getUser().getEmail().isBlank())
                ? overtimeRequest.getUser().getEmail()
                : null;
        String subject = "Overtime Request " + overTimeStatus;
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm");
        Map<String, Object> model = new HashMap<>();
        model.put("userFullName", overtimeRequest.getUser().getFullName());
        model.put("status", overTimeStatus.name());
        model.put("startTime", overtimeRequest.getStartTime() != null ? overtimeRequest.getStartTime().format(timeFormatter) : "");
        model.put("endTime", overtimeRequest.getEndTime() != null ? overtimeRequest.getEndTime().format(timeFormatter) : "");
        model.put("duration", overtimeRequest.getDuration());
        model.put("overTimeType", overtimeRequest.getOverTimeType() != null ? overtimeRequest.getOverTimeType().name() : "");
        model.put("reason", overtimeRequest.getReason() != null ? overtimeRequest.getReason() : "");
        try {
            emailService.sendHtmlEmail(email, subject, "email/overtime-approval-to-user", model);
        } catch (Exception e) {
            log.warn("Failed to send overtime approval email to user: {}", e.getMessage());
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

    public Optional<Overtime> getOverTimeByOverTimeRequestIdAndUserId(Long overTimeRequestId, Long userId) {
        Optional<Overtime> optionalOvertimeRequest = overTimeRequestRepository.findByIdAndUser_Id(overTimeRequestId,
                userId);

        if (optionalOvertimeRequest.isPresent()) {
            currentCompany.requireOwn(optionalOvertimeRequest.get().getUser());
            return optionalOvertimeRequest;
        } else {
            throw new NotFoundExceptionClass("Data of overTimeRequestId and userId is not found");
        }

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
        Set<String> holidayDates = loadHolidayDates(orgIdOf(overtimeUser));

        // Validate overtime type against overtime date (like in request method)
        switch (request.getOverTimeType()) {
            case WEEK_DAY:
                if (isWeekend(overtimeRequest.getOvertimeDate()) || isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEK DAY only allows weekdays (not weekends or holidays).");
                }
                break;

            case WEEKEND:
                if (!isWeekend(overtimeRequest.getOvertimeDate()) || isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
                    throw new InternalServerErrorException(
                            "OvertimeType WEEKEND only allows weekends (not weekdays or holidays).");
                }
                break;

            case HOLIDAY:
                if (!isHoliday(overtimeRequest.getOvertimeDate(), holidayDates)) {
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
        requireMinimum(overtimeUser, totalMinutes);

        // Validate duration based on overtime type (like in request method)
        if (request.getOverTimeType() == WEEK_DAY) {
            // Policy: Ministry of Labor limits to 2 hours per day normally
            // If more than 2 hours, must be exceptional and urgent (requires '**' in
            // reason)
            // Maximum calculation is 3 hours only

            requireWeekdayLength(overtimeUser, calculatedDuration, overtimeRequest.getReason());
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
        String duration = calculateDuration(startTime, endTime);
        overtimeRequest.setDuration(duration);

        // Save updated record
        Overtime saved = overTimeRequestRepository.save(overtimeRequest);

        // Convert entity → DTO
        return convertToResponseDTO(saved);
    }

    /**
     * Returns the next approver in the approval line for this overtime request (first in
     * approver list who has not yet approved/rejected). Used so only the next manager sees the request.
     */
    private User getNextApproverForOvertime(Overtime overtimeRequest) {
        if (overtimeRequest.getApprover() == null || overtimeRequest.getApprover().isEmpty()) {
            return null;
        }
        for (User approver : overtimeRequest.getApprover()) {
            boolean hasActed = overtimeRequest.getManagerApprovals() != null
                    && overtimeRequest.getManagerApprovals().keySet().stream()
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
    private boolean overtimeVisibleToManager(Overtime overtimeRequest, User manager) {
        boolean isApprover = overtimeRequest.getApprover() != null
                && overtimeRequest.getApprover().stream().anyMatch(a -> a.getId().equals(manager.getId()));
        if (!isApprover) {
            return false;
        }
        if (overtimeRequest.getStatus() == OverTimeStatus.REQUEST
                || overtimeRequest.getStatus() == OverTimeStatus.PENDING) {
            User next = getNextApproverForOvertime(overtimeRequest);
            boolean isNextApprover = next != null && next.getId().equals(manager.getId());
            boolean hasAlreadyApproved = overtimeRequest.getManagerApprovals() != null
                    && overtimeRequest.getManagerApprovals().entrySet().stream()
                            .anyMatch(e -> e.getKey().getId().equals(manager.getId())
                                    && e.getValue() == OverTimeStatus.ACCEPTED);
            return isNextApprover || hasAlreadyApproved;
        }
        return true;
    }

    public OvertimeRequestSummaryResponseDTO findAllOvertimeRequest(LocalDate startDate, LocalDate endDate,
            String dvsn_CD, int page, int size, String sortDirection) {
        User user = userService.getLoggedInUser();
        Pageable pageable = PageRequest.of(page, size);
        Set<Role> roles = user.getRoles() != null ? user.getRoles() : Set.of();

        String orgId = currentCompany.id();

        if (roles.contains(Role.HR_ADMIN)) {
            Page<Overtime> overtimeRequests = overTimeRequestRepository.findAllByRequestDateBetween(startDate, endDate,
                    dvsn_CD, orgId, pageable);

            // Get all overtime requests in date range for counting (without pagination)
            List<Overtime> allOvertimeInRange = overTimeRequestRepository.findAllOvertimeInTimeframe(dvsn_CD, startDate,
                    endDate, orgId);

            // Calculate counts
            long requestCount = allOvertimeInRange.stream()
                    .filter(overtime -> !overtime.getUser().getId().equals(user.getId()))
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.REQUEST)
                    .count();

            long pendingCount = allOvertimeInRange.stream()
                    .filter(overtime -> !overtime.getUser().getId().equals(user.getId()))
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.PENDING)
                    .count();

            long rejectedCount = allOvertimeInRange.stream()
                    .filter(overtime -> !overtime.getUser().getId().equals(user.getId()))
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.REJECTED)
                    .count();

            long acceptedCount = allOvertimeInRange.stream()
                    .filter(overtime -> !overtime.getUser().getId().equals(user.getId()))
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.ACCEPTED)
                    .count();

            // Total count = REQUEST + PENDING only
            long totalCount = requestCount + pendingCount;

            List<OverTimeResponseDto> filteredResponses = overtimeRequests.getContent().stream()
                    .filter(overtime -> !overtime.getUser().getId().equals(user.getId())) // exclude own
                    .map(this::convertToResponseDTO)
                    .toList();

            Page<OverTimeResponseDto> pageResult = new PageImpl<>(filteredResponses, pageable,
                    overtimeRequests.getTotalElements());
            return new OvertimeRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                    acceptedCount, totalCount);

        } else if (roles.contains(Role.MANAGER_ADMIN)) {
            if (!roles.contains(Role.MANAGER_ADMIN)) {
                throw new ForbiddenException("You do not have permission to view this resource");
            }

            // Get overtime requests where user is an approver only
            List<Overtime> approverOvertimeRequests = overTimeRequestRepository
                    .findByApproverIdAndCompany(user.getId(), orgId);

            // Filter: date range, and (for REQUEST/PENDING) only show if this manager is
            // the next in approval line (M1 first, then M2 after M1 approves, then M3)
            List<Overtime> filteredApproverOvertimeRequests = approverOvertimeRequests.stream()
                    .filter(overtimeRequest -> {
                        // Check date range
                        boolean inDateRange = !overtimeRequest.getOvertimeDate().isAfter(endDate) &&
                                !overtimeRequest.getOvertimeDate().isBefore(startDate);
                        if (!inDateRange) {
                            return false;
                        }
                        return overtimeVisibleToManager(overtimeRequest, user);
                    })
                    .sorted((o1, o2) -> {
                        Map<OverTimeStatus, Integer> priorityMap = Map.of(
                                OverTimeStatus.REQUEST, 1,
                                OverTimeStatus.PENDING, 2,
                                OverTimeStatus.REJECTED, 3,
                                OverTimeStatus.ACCEPTED, 4);
                        int p1 = priorityMap.getOrDefault(o1.getStatus(), 5);
                        int p2 = priorityMap.getOrDefault(o2.getStatus(), 5);
                        if (p1 != p2) {
                            return Integer.compare(p1, p2);
                        }
                        return o2.getRequestDate().compareTo(o1.getRequestDate()); // DESC
                    })
                    .toList();

            // Calculate counts
            long requestCount = filteredApproverOvertimeRequests.stream()
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.REQUEST)
                    .count();

            long pendingCount = filteredApproverOvertimeRequests.stream()
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.PENDING)
                    .count();

            long rejectedCount = filteredApproverOvertimeRequests.stream()
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.REJECTED)
                    .count();

            long acceptedCount = filteredApproverOvertimeRequests.stream()
                    .filter(overtime -> overtime.getStatus() == OverTimeStatus.ACCEPTED)
                    .count();

            // Total count = REQUEST + PENDING only
            long totalCount = requestCount + pendingCount;

            // Apply pagination manually
            int start = (int) pageable.getOffset();
            int end = Math.min((start + pageable.getPageSize()), filteredApproverOvertimeRequests.size());
            List<Overtime> paginatedRequests = start < filteredApproverOvertimeRequests.size()
                    ? filteredApproverOvertimeRequests.subList(start, end)
                    : new ArrayList<>();

            // Convert to response DTOs
            List<OverTimeResponseDto> responseDTOs = paginatedRequests.stream()
                    .map(this::convertToResponseDTO)
                    .collect(Collectors.toList());

            // Create a new PageImpl with the filtered and paginated results
            Page<OverTimeResponseDto> pageResult = new PageImpl<>(responseDTOs, pageable,
                    filteredApproverOvertimeRequests.size());
            return new OvertimeRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                    acceptedCount, totalCount);
        } else {
            throw new ForbiddenException("You do not have permission to view this resource");
        }
    }

    public List<Overtime> getOvertimeRequestRequestedToLoggedInUser() {
        User user = userService.getLoggedInUser();
        if (user == null) {
            throw new RuntimeException("No Logg-in user found");
        }

        return overTimeRequestRepository.findByApproverIdAndCompany(user.getId(), currentCompany.id());
    }

    public List<Overtime> getOvertimeRequestsByApprover(String approverLoginId) {
        return overTimeRequestRepository.findByApproverLoginIdAndCompany(approverLoginId, currentCompany.id());
    }

    public List<Overtime> getOvertimeRequestsRequestedToApprover() {
        User user = userService.getLoggedInUser();
        return overTimeRequestRepository.findByApproverIdAndCompany(user.getId(), currentCompany.id());
    }

    public List<Overtime> getOverTimeByApprover(String approverLoginId) {
        return overTimeRequestRepository.findByApproverLoginIdAndCompany(approverLoginId, currentCompany.id());
    }

    public Page<OverTimeResponseDto> getLoggedInUserOvertimeRequests(LocalDate startDate, LocalDate endDate, int page,
            int size, String sortDirection) {
        User user = userService.getLoggedInUser();
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "overtimeDate"));
        Page<Overtime> overtimeRequests = overTimeRequestRepository.findByUserAndRequestDateBetween(user, startDate,
                endDate, pageable);
        return overtimeRequests.map(this::convertToResponseDTO);
    }

    public OvertimeRequestSummaryResponseDTO getLoggedInUserOvertimeRequestsWithCounts(LocalDate startDate,
            LocalDate endDate, int page, int size, String sortDirection) {
        User user = userService.getLoggedInUser();
        Pageable pageable = PageRequest.of(page, size);
        Page<Overtime> overtimeRequests = overTimeRequestRepository.findByUserAndRequestDateBetween(user, startDate,
                endDate, pageable);

        List<Overtime> allInRange = overTimeRequestRepository.findAllByUserAndRequestDateBetween(user, startDate,
                endDate);
        long requestCount = allInRange.stream().filter(o -> o.getStatus() == OverTimeStatus.REQUEST).count();
        long pendingCount = allInRange.stream().filter(o -> o.getStatus() == OverTimeStatus.PENDING).count();
        long rejectedCount = allInRange.stream().filter(o -> o.getStatus() == OverTimeStatus.REJECTED).count();
        long acceptedCount = allInRange.stream().filter(o -> o.getStatus() == OverTimeStatus.ACCEPTED).count();
        long totalCount = requestCount + pendingCount;

        List<OverTimeResponseDto> content = overtimeRequests.getContent().stream().map(this::convertToResponseDTO)
                .collect(Collectors.toList());
        Page<OverTimeResponseDto> pageResult = new PageImpl<>(content, pageable, overtimeRequests.getTotalElements());
        return new OvertimeRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                acceptedCount, totalCount);
    }

    public List<OverTimeResponseDto> getOverTimeByYearWithUserLogin(int year) {
        User user = userService.getLoggedInUser();
        List<Overtime> overtimeRequests = overTimeRequestRepository.findByUser(user);

        List<Overtime> filterOvertimeyear = overtimeRequests.stream()
                .filter(overtimeRequest -> overtimeRequest.getRequestDate().getYear() == year)
                .toList();

        return filterOvertimeyear.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());

    }

    public List<OverTimeResponseDto> getOverTimeByDepartment(Long departmentId, LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) {
        String orgId = currentCompany.id();
        Department department = departmentRepository.findById(departmentId)
                .filter(d -> d.getOrganization() != null && orgId.equals(d.getOrganization().getId()))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Not found."));
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "overtimeDate"));
        Page<Overtime> overtimeRequests = overTimeRequestRepository.findByDepartment(department, orgId, startDate, endDate,
                pageable);
        return overtimeRequests.stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());

    }

    public OverTimeResponseDto getLoggedInUserOvertimeRequestsByOverTimeId(Long overTimeRequestId) {
        Overtime overtimeRequest = overTimeRequestRepository.findById(overTimeRequestId)
                .orElseThrow(() -> new NotFoundExceptionClass("Overtime id not found"));
        // Requests of other companies look like they do not exist
        if (!currentCompany.owns(overtimeRequest.getUser())) {
            throw new NotFoundExceptionClass("Overtime id not found");
        }
        return convertToResponseDTO(overtimeRequest);
    }

    public int countOvertimeRequestByUser() {
        User user = userService.getLoggedInUser();
        LocalDate firstDayOfMonth = YearMonth.now().atDay(1);
        LocalDate lastDayOfMonth = YearMonth.now().atEndOfMonth();
        // Count by overtime_date so it aligns with overtimeHourCount (both = overtime
        // worked this month)
        return overTimeRequestRepository.countOTApprovedStatus(user.getId(), firstDayOfMonth, lastDayOfMonth);
    }

    public String countOvertimeDurationRequestByUser() {
        User user = userService.getLoggedInUser();
        LocalDate firstDayOfMonth = YearMonth.now().atDay(1);
        LocalDate lastDayOfMonth = YearMonth.now().atEndOfMonth();
        Integer totalMinutes = overTimeRequestRepository.countOTApprovedDuration(user.getId(), firstDayOfMonth,
                lastDayOfMonth);

        if (totalMinutes == null) {
            totalMinutes = 0;
        }

        return DurationFormatUtils.formatHoursAndMinutesCompact(totalMinutes);
    }

    private OverTimeResponseDto convertToResponseDTO(Overtime overtimeRequest) {
        OverTimeResponseDto responseDTO = new OverTimeResponseDto();
        responseDTO.setId(overtimeRequest.getId());

        // Convert full User to UserDto for the requester (with manager hierarchy for
        // main user)
        responseDTO.setUser(DtoConverter.convertUserToUserDTO(overtimeRequest.getUser(), true)); // true = include
                                                                                                 // manager hierarchy

        responseDTO.setRequestDate(overtimeRequest.getRequestDate());
        responseDTO.setOvertimeDate(overtimeRequest.getOvertimeDate());
        responseDTO.setStartTime(overtimeRequest.getStartTime());
        responseDTO.setEndTime(overtimeRequest.getEndTime());
        responseDTO.setOverTimeType(overtimeRequest.getOverTimeType());
        responseDTO.setDuration(overtimeRequest.getDuration());
        responseDTO.setReason(overtimeRequest.getReason());
        responseDTO.setStatus(overtimeRequest.getStatus().toString());

        // Include manager approval/rejection loginIds derived from managerApprovals
        // map
        // Note: This includes both manager approvals and HR_ADMIN approvals/rejections
        if (overtimeRequest.getManagerApprovals() != null && !overtimeRequest.getManagerApprovals().isEmpty()) {
            List<ManagerApproveLineDTO> approvedManagers = overtimeRequest.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == OverTimeStatus.ACCEPTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(overtimeRequest.getApprovedDate());
                        return dto;
                    })
                    .collect(Collectors.toList());

            List<ManagerApproveLineDTO> rejectedManagers = overtimeRequest.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == OverTimeStatus.REJECTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(overtimeRequest.getRejectedDate());
                        return dto;
                    })
                    .collect(Collectors.toList());
            responseDTO.setManagerApproved(approvedManagers);
            responseDTO.setManagerRejected(rejectedManagers);
        }

        // Convert approvers to lightweight UserDto objects (without manager hierarchy
        // for performance)
        if (overtimeRequest.getApprover() != null) {
            List<UserDto> approverDtos = overtimeRequest.getApprover().stream()
                    .map(user -> DtoConverter.convertUserToUserDTO(user, false)) // false = no manager hierarchy
                    .collect(Collectors.toList());
            responseDTO.setApprover(approverDtos);
        }

        // Convert referrer to lightweight UserDto object (without manager hierarchy for
        // performance)
        if (overtimeRequest.getReferrers() != null) {
            responseDTO.setReferrers(DtoConverter.convertUserToUserDTO(overtimeRequest.getReferrers(), false)); // false
                                                                                                                // = no
                                                                                                                // manager
                                                                                                                // hierarchy
        }
        responseDTO.setCreatedDate(overtimeRequest.getCreatedDate());
        responseDTO.setLastUpdatedDate(overtimeRequest.getLastUpdatedDate());

        return responseDTO;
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

    private double rule(User user, String key) {
        return rules.getObject().num(orgIdOf(user), "overtime", key);
    }

    /** The company's minimum overtime length (Overtime policy). */
    private void requireMinimum(User user, long minutes) {
        double min = rule(user, "minHours");
        if (minutes < Math.round(min * 60)) {
            throw new IllegalArgumentException(String.format("Overtime must be at least %s hour%s.", fmtHours(min), min == 1 ? "" : "s"));
        }
    }

    /**
     * Weekday overtime (Overtime policy): up to the normal maximum; longer only for urgent work marked "**" at the
     * start of the reason, up to the urgent maximum. Both stay within the legal 10-hour working day.
     */
    private void requireWeekdayLength(User user, Duration d, String reason) {
        double normal = rule(user, "weekdayNormalMaxHours"), urgent = rule(user, "weekdayExceptionalMaxHours");
        long minutes = d.toMinutes();
        if (minutes > Math.round(urgent * 60)) {
            throw new IllegalArgumentException(String.format("On a weekday, overtime cannot be longer than %s hours.", fmtHours(urgent)));
        }
        if (minutes > Math.round(normal * 60) && (reason == null || !reason.startsWith("**"))) {
            throw new IllegalArgumentException(String.format(
                    "Weekday overtime over %s hours is only for urgent work: start the reason with '**'.", fmtHours(normal)));
        }
    }

    /** Cambodian Labour Law: a working day, overtime included, may not exceed 10 hours. */
    public static final int LEGAL_MAX_DAY_HOURS = 10;

    /** Refuses overtime on a day outside the period HR generated for that month. */
    private void requireInsidePeriod(User user, LocalDate date) {
        if (date == null) return;
        overtimeBalanceService.findByUserAndYearAndMonth(user, date.getYear(), date.getMonthValue()).ifPresent(b -> {
            if ((b.getValidFrom() != null && date.isBefore(b.getValidFrom()))
                    || (b.getValidUntil() != null && date.isAfter(b.getValidUntil()))) {
                throw new IllegalArgumentException(String.format(
                        "Overtime on %s is outside the overtime period (%s to %s).", date,
                        b.getValidFrom() == null ? date.withDayOfMonth(1) : b.getValidFrom(),
                        b.getValidUntil() == null ? YearMonth.from(date).atEndOfMonth() : b.getValidUntil()));
            }
        });
    }

    /** The monthly limit HR set for that month, if the month was started. */
    private Optional<Double> overtimeBalanceLimit(User user, LocalDate date) {
        LocalDate d = date == null ? LocalDate.now() : date;
        return overtimeBalanceService.findByUserAndYearAndMonth(user, d.getYear(), d.getMonthValue())
                .map(com.kosign.bizweb_lms.overtime.model.OvertimeBalance::getMonthlyLimitHours);
    }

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

    private static String fmtHours(double h) {
        return h == Math.rint(h) ? String.valueOf((long) h) : String.valueOf(h);
    }
}
