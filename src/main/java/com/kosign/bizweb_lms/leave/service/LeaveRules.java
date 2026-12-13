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
import org.springframework.stereotype.Component;

/** Leave calendar and rule checks: weekends, holidays, workday fractions, enough days left, company ownership, and who may see / approve next. */
@Component
@RequiredArgsConstructor
public class LeaveRules {

    private final LeaveRepository leaveRepository;
    private final UserRepository userRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final DepartmentRepository departmentRepository;
    private final CurrentCompany currentCompany;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.policy.service.CompanyRuleService> rules;
    private final org.springframework.beans.factory.ObjectProvider<LeaveBalanceService> leaveBalanceService;
    private static final Set<String> HR_VERIFIED_LEAVE_TYPES = Set.of(
            "SICK_LEAVE", "SPECIAL_LEAVE", "MATERNITY_LEAVE"
    );

    static String days(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    /** Public holidays of one company (holidays are per company). */
    Set<String> loadHolidayDates(String orgId) {
        if (orgId == null) return new HashSet<>();
        return publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId).stream()
                .map(Public_Holiday::getDate)
                .collect(Collectors.toSet());
    }

    /** Leave with this id if it belongs to the signed-in user's company, else "not found". */
    Leave ownLeave(Long leaveId) {
        Leave leave = leaveRepository.findById(leaveId)
                .orElseThrow(() -> new NotFoundExceptionClass("Leave id not found"));
        if (!currentCompany.owns(leave.getUser())) {
            throw new NotFoundExceptionClass("Leave id not found");
        }
        return leave;
    }

    /** Department with this id if it belongs to the signed-in user's company, else "not found". */
    Department ownDepartment(Long departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new NotFoundExceptionClass("department id not found"));
        if (department.getOrganization() == null
                || !Objects.equals(department.getOrganization().getId(), currentCompany.id())) {
            throw new NotFoundExceptionClass("department id not found");
        }
        return department;
    }

    /** Users with these login ids inside one company (login ids are only unique per company). */
    List<User> usersByLoginIdsInCompany(Collection<String> loginIds, String orgId) {
        return userRepository.findAllByLoginIdIn(new ArrayList<>(loginIds)).stream()
                .filter(u -> u.getOrganization() != null && Objects.equals(u.getOrganization().getId(), orgId))
                .toList();
    }

    private boolean isHoliday(LocalDate date, Set<String> holidayDates) {
        return holidayDates.contains(date.toString());
    }

    boolean isHrVerifiedLeaveType(Leave leave) {
        return leave.getLeaveType() != null
                && HR_VERIFIED_LEAVE_TYPES.contains(leave.getLeaveType().getId());
    }

    public boolean isWeekend(LocalDate date) {
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    void validateNotWeekendOrHoliday(LocalDate date, String label, Set<String> holidayDates) {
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
    boolean leaveVisibleToManager(Leave leave, User manager) {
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
    void checkEnoughDays(User user, LeaveType leaveType, int year, double requested, String orgId) throws Exception {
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

    /** Workday fraction using the signed-in user's company holidays (request context only). */
    public double calculateWorkdayFraction(LocalDate startDate, LocalDate endDate, WorkShift startShift,
            WorkShift endShift) {
        return calculateWorkdayFraction(startDate, endDate, startShift, endShift,
                loadHolidayDates(currentCompany.id()));
    }

    /** Another company's leave answers as "not found". */
    Leave leaveInCompany(Long leaveId, String orgId) {
        return leaveRepository.findById(leaveId)
                .filter(l -> l.getUser() != null && l.getUser().getOrganization() != null
                        && orgId.equals(l.getUser().getOrganization().getId()))
                .orElseThrow(() -> new com.kosign.bizweb_lms.common.exception.AuthException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Leave request not found."));
    }
}
