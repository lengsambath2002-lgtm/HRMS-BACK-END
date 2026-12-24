package com.lsb.hrms.leave.service;

import com.lsb.hrms.calendar.model.Public_Holiday;
import com.lsb.hrms.calendar.repository.PublicHolidayRespository;
import com.lsb.hrms.employee.dto.ManagerDto;
import com.lsb.hrms.employee.dto.UserDto;
import com.lsb.hrms.employee.model.ManageUser;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.ManageUseRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.leave.dto.LeaveByUserListDTO;
import com.lsb.hrms.leave.dto.LeaveRequestDTO;
import com.lsb.hrms.leave.dto.LeaveRequestSummaryResponseDTO;
import com.lsb.hrms.leave.dto.LeaveResponseDTO;
import com.lsb.hrms.leave.model.Leave;
import com.lsb.hrms.leave.model.LeaveBalance;
import com.lsb.hrms.leave.model.LeaveHistory;
import com.lsb.hrms.leave.model.LeaveType;
import com.lsb.hrms.leave.repository.LeaveHistoryRepository;
import com.lsb.hrms.leave.repository.LeaveRepository;
import com.lsb.hrms.leave.repository.LeaveTypeRepository;
import com.lsb.hrms.notification.dto.NotificationRequest;
import com.lsb.hrms.notification.dto.WebPushNotificationRequest;
import com.lsb.hrms.notification.model.NotificationModel;
import com.lsb.hrms.notification.model.UserNotification;
import com.lsb.hrms.notification.model.UserNotificationReceiver;
import com.lsb.hrms.notification.repository.NotificationRepository;
import com.lsb.hrms.notification.repository.UserNotificationReceiverRepository;
import com.lsb.hrms.org.dto.ManagerApproveLineDTO;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.common.async.ServiceAsync;
import com.lsb.hrms.leave.controller.LeaveController;
import com.lsb.hrms.common.exception.ForbiddenException;
import com.lsb.hrms.common.exception.InternalServerErrorException;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import com.lsb.hrms.common.exception.NullPointerExceptionClass;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.schedule.model.WorkShift;
import com.lsb.hrms.common.tenant.CompanySettings;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.auth.service.EmailService;
import com.lsb.hrms.notification.service.NotificationService;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.common.storage.StorageService;
import com.lsb.hrms.common.util.DtoConverter;
import com.lsb.hrms.org.service.FindLevelManager;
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

/** Read-only lists, counts and lookups of leave requests. */
@Service
@RequiredArgsConstructor
public class LeaveQueryService {

    private final LeaveRepository leaveRepository;
    private final UserService userService;
    private final CurrentCompany currentCompany;
    private final LeaveRules leaveRules;
    private final LeaveResponses leaveResponses;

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
                    .map(leaveResponses::convertToResponseDTO)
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
                        return leaveRules.leaveVisibleToManager(leave, user);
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
                    .map(leaveResponses::convertToResponseDTO)
                    .collect(Collectors.toList());

            // Create a new PageImpl with the filtered and paginated results
            Page<LeaveResponseDTO> pageResult = new PageImpl<>(responseDTOs, pageable, filteredApproverLeaves.size());
            return new LeaveRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                    acceptedCount, totalCount);

        } else {
            throw new ForbiddenException("You do not have permission to view this resource");
        }
    }

    /**
     * The total_count GET /team/leave-requests returns for the signed-in user (REQUEST + PENDING in the
     * range, seen the way that list sees them), counted without building the list. Null when that
     * list would refuse the user (neither HR admin nor manager).
     */
    @Transactional(readOnly = true)
    public Long pendingApprovalCount(LocalDate startDate, LocalDate endDate) {
        User user = userService.getLoggedInUser();
        Set<Role> roles = user.getRoles() != null ? user.getRoles() : Set.of();
        List<LeaveStatus> open = List.of(LeaveStatus.REQUEST, LeaveStatus.PENDING);
        if (roles.contains(Role.HR_ADMIN)) {
            return leaveRepository.countOpenForHr(startDate, endDate, currentCompany.id(), open, user.getId());
        }
        if (roles.contains(Role.MANAGER_ADMIN)) {
            return leaveRepository.findOpenForApprover(user.getId(), currentCompany.id(), open, startDate, endDate).stream()
                    .filter(leave -> leaveRules.leaveVisibleToManager(leave, user))
                    .count();
        }
        return null;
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

        List<LeaveResponseDTO> content = leaves.getContent().stream().map(leaveResponses::convertToResponseDTO).toList();
        Page<LeaveResponseDTO> pageResult = new PageImpl<>(content, pageable, leaves.getTotalElements());
        return new LeaveRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount, acceptedCount,
                totalCount);
    }

    public LeaveResponseDTO getLeaveById(Long leave_id) throws Exception {

        Leave leave = leaveRules.ownLeave(leave_id);
        if (!canView(userService.getLoggedInUser(), leave.getUser(), leave.getApprover(),
                leave.getManagerApprovals() == null ? null : leave.getManagerApprovals().keySet())) {
            throw new NotFoundExceptionClass("Leave id not found");
        }
        return leaveResponses.convertToResponseDTO(leave);

    }

    /**
     * Who may open one request: the person who asked, one of its approvers (delegates are already in
     * that list), or an HR admin. Anyone else in the company gets "not found", as if it did not exist.
     */
    private static boolean canView(User viewer, User owner, Collection<User> approvers, Collection<User> decidedBy) {
        if (owner != null && owner.getId().equals(viewer.getId())) return true;
        if (viewer.getRoles() != null && viewer.getRoles().contains(Role.HR_ADMIN)) return true;
        java.util.function.Predicate<Collection<User>> has = list -> list != null
                && list.stream().anyMatch(u -> u.getId().equals(viewer.getId()));
        return has.test(approvers) || has.test(decidedBy);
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
     * - Leave's status (rejected and cancelled requests are left out)
     *
     * @return A list of {@link com.lsb.hrms.leave.dto.LeaveByUserListDTO}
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
            // a rejected or withdrawn request is not time off: showing it next to the approved
            // request for the same days drew the person twice on the calendar
            if (leave.getStatus() == LeaveStatus.REJECTED || leave.getStatus() == LeaveStatus.CANCELLED) {
                continue;
            }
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
}
