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
        return leaveResponses.convertToResponseDTO(leave);

    }

    public List<LeaveResponseDTO> getLeaveByLeaveTypeId(String leaveTypeId) throws Exception {
        List<Leave> leaves = leaveRepository.findByLeaveType(leaveTypeId, currentCompany.id());
        if (leaves.isEmpty()) {
            throw new NotFoundExceptionClass("Leave type id not found");
        }

        return leaves.stream()
                .map(leaveResponses::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByYearWithUserLogin(int year) throws Exception {
        User user = userService.getLoggedInUser();

        List<Leave> leaves = leaveRepository.findByUser(user);

        List<Leave> filterLeave = leaves.stream()
                .filter(leave -> leave.getStartDate().getYear() == year || leave.getEndDate().getYear() == year)
                .toList();

        return filterLeave.stream()
                .map(leaveResponses::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByDepartment(Long departmentId, LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) throws Exception {
        Department department = leaveRules.ownDepartment(departmentId);
        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "startDate"));
        Page<Leave> leaves = leaveRepository.findByDepartmentAndRequestDateBetween(department, startDate, endDate,
                pageable);
        return leaves.stream()
                .map(leaveResponses::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public List<LeaveResponseDTO> getLeaveByTeamMember(Long departmentId, LocalDate startDate, LocalDate endDate,
            int page, int size, String sortDirection) throws Exception {
        Department department = leaveRules.ownDepartment(departmentId);

        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "startDate"));
        Page<Leave> leaves = leaveRepository.findByDepartmentAndRequestDateBetween(department, startDate, endDate,
                pageable);
        List<Leave> filteredLeaves = leaves.stream()
                .filter(leave -> leave.getUser().getRoles() != null &&
                        !leave.getUser().getRoles().contains(Role.MANAGER_ADMIN))
                .toList();

        return filteredLeaves.stream()
                .map(leaveResponses::convertToResponseDTO)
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
}
