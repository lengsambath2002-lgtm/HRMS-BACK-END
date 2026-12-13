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
import org.springframework.stereotype.Component;

/** Overtime calendar and company-rule checks: weekends, holidays, minimum length, weekday cap, balance period, and who may see / approve next. */
@Component
@RequiredArgsConstructor
public class OvertimeRules {

    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.policy.service.CompanyRuleService> rules;
    private final UserRepository userRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final OvertimeBalanceService overtimeBalanceService;

    public boolean isWeekend(LocalDate date) {
        return date.getDayOfWeek().getValue() >= 6;
    }

    /** Public holidays of one company (holidays are per company). */
    Set<String> loadHolidayDates(String orgId) {
        if (orgId == null) {
            return Collections.emptySet();
        }
        return publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId).stream()
                .map(Public_Holiday::getDate)
                .collect(Collectors.toSet());
    }

    static String orgIdOf(User user) {
        return CompanySettings.orgOf(user);
    }

    /** An HR_ADMIN in the "HR" department of the given company (same rule as before, per company), or null. */
    User findCompanyHrUser(Organization organization) {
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

    boolean isHoliday(LocalDate date, Set<String> holidayDates) {
        return holidayDates.contains(date.toString());
    }

    /**
     * Returns duration as "Xh Ym" (e.g. "1h 30m") for overtime request/response.
     */
    String calculateDuration(LocalTime startTime, LocalTime endTime) {
        Duration duration = Duration.between(startTime, endTime);

        long hours = duration.toHours();
        long minutes = duration.toMinutes() % 60;

        return String.format("%dh %dm", hours, minutes);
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
    boolean overtimeVisibleToManager(Overtime overtimeRequest, User manager) {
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

    private double rule(User user, String key) {
        return rules.getObject().num(orgIdOf(user), "overtime", key);
    }

    /** The company's minimum overtime length (Overtime policy). */
    void requireMinimum(User user, long minutes) {
        double min = rule(user, "minHours");
        if (minutes < Math.round(min * 60)) {
            throw new IllegalArgumentException(String.format("Overtime must be at least %s hour%s.", fmtHours(min), min == 1 ? "" : "s"));
        }
    }

    /**
     * Weekday overtime (Overtime policy): up to the normal maximum; longer only for urgent work marked "**" at the
     * start of the reason, up to the urgent maximum. Both stay within the legal 10-hour working day.
     */
    void requireWeekdayLength(User user, Duration d, String reason) {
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

    /** Refuses overtime on a day outside the period HR generated for that month. */
    void requireInsidePeriod(User user, LocalDate date) {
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
    Optional<Double> overtimeBalanceLimit(User user, LocalDate date) {
        LocalDate d = date == null ? LocalDate.now() : date;
        return overtimeBalanceService.findByUserAndYearAndMonth(user, d.getYear(), d.getMonthValue())
                .map(com.kosign.bizweb_lms.overtime.model.OvertimeBalance::getMonthlyLimitHours);
    }

    static String fmtHours(double h) {
        return h == Math.rint(h) ? String.valueOf((long) h) : String.valueOf(h);
    }
}
