package com.lsb.hrms.overtime.service;

import com.lsb.hrms.calendar.model.Public_Holiday;
import com.lsb.hrms.calendar.repository.PublicHolidayRespository;
import com.lsb.hrms.employee.dto.ManagerDto;
import com.lsb.hrms.employee.dto.UserDto;
import com.lsb.hrms.employee.model.ManageUser;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.ManageUseRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.notification.dto.NotificationRequest;
import com.lsb.hrms.notification.dto.WebPushNotificationRequest;
import com.lsb.hrms.notification.model.NotificationModel;
import com.lsb.hrms.notification.model.UserNotification;
import com.lsb.hrms.notification.model.UserNotificationReceiver;
import com.lsb.hrms.notification.repository.NotificationRepository;
import com.lsb.hrms.notification.repository.UserNotificationReceiverRepository;
import com.lsb.hrms.org.dto.ManagerApproveLineDTO;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.overtime.dto.OverTimeRequestDTO;
import com.lsb.hrms.overtime.dto.OverTimeResponseDto;
import com.lsb.hrms.overtime.dto.OvertimeRequestSummaryResponseDTO;
import com.lsb.hrms.overtime.model.OvertimeHistory;
import com.lsb.hrms.overtime.repository.OverTimeRequestRepository;
import com.lsb.hrms.overtime.repository.OvertimeHistoryRepository;
import com.lsb.hrms.schedule.model.HourSet;
import com.lsb.hrms.common.async.ServiceAsync;
import com.lsb.hrms.common.exception.ForbiddenException;
import com.lsb.hrms.common.exception.InternalServerErrorException;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import com.lsb.hrms.common.exception.NullPointerExceptionClass;
import com.lsb.hrms.overtime.model.Overtime;
import com.lsb.hrms.overtime.model.OvertimeRequestTime;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.overtime.model.OverTimeStatus;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.auth.service.EmailService;
import com.lsb.hrms.notification.service.NotificationService;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.common.storage.StorageService;
import com.lsb.hrms.common.util.DurationFormatUtils;
import com.lsb.hrms.common.util.DtoConverter;
import com.lsb.hrms.org.service.FindLevelManager;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CompanySettings;
import com.lsb.hrms.common.tenant.CurrentCompany;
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
import static com.lsb.hrms.overtime.model.OverTimeType.*;

/** Read-only lists and lookups of overtime requests. */
@Service
@RequiredArgsConstructor
public class OvertimeQueryService {

    private final OverTimeRequestRepository overTimeRequestRepository;
    private final UserService userService;
    private final DepartmentRepository departmentRepository;
    private final CurrentCompany currentCompany;
    private final OvertimeRules overtimeRules;

    /**
     * The total_count GET /team/overtime-requests returns for the signed-in user (REQUEST + PENDING in
     * the range, seen the way that list sees them), counted without building the list. Null when that
     * list would refuse the user (neither HR admin nor manager).
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Long pendingApprovalCount(LocalDate startDate, LocalDate endDate) {
        User user = userService.getLoggedInUser();
        Set<Role> roles = user.getRoles() != null ? user.getRoles() : Set.of();
        List<OverTimeStatus> open = List.of(OverTimeStatus.REQUEST, OverTimeStatus.PENDING);
        if (roles.contains(Role.HR_ADMIN)) {
            return overTimeRequestRepository.countOpenForHr(startDate, endDate, currentCompany.id(), open, user.getId());
        }
        if (roles.contains(Role.MANAGER_ADMIN)) {
            return overTimeRequestRepository.findOpenForApprover(user.getId(), currentCompany.id(), open, startDate, endDate).stream()
                    .filter(o -> overtimeRules.overtimeVisibleToManager(o, user))
                    .count();
        }
        return null;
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
                    .map(OvertimeResponses::convertToResponseDTO)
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
                        return overtimeRules.overtimeVisibleToManager(overtimeRequest, user);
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
                    .map(OvertimeResponses::convertToResponseDTO)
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

        List<OverTimeResponseDto> content = overtimeRequests.getContent().stream().map(OvertimeResponses::convertToResponseDTO)
                .collect(Collectors.toList());
        Page<OverTimeResponseDto> pageResult = new PageImpl<>(content, pageable, overtimeRequests.getTotalElements());
        return new OvertimeRequestSummaryResponseDTO(pageResult, requestCount, pendingCount, rejectedCount,
                acceptedCount, totalCount);
    }

    public OverTimeResponseDto getLoggedInUserOvertimeRequestsByOverTimeId(Long overTimeRequestId) {
        Overtime overtimeRequest = overTimeRequestRepository.findById(overTimeRequestId)
                .orElseThrow(() -> new NotFoundExceptionClass("Overtime id not found"));
        // Requests of other companies look like they do not exist
        if (!currentCompany.owns(overtimeRequest.getUser())
                || !canView(userService.getLoggedInUser(), overtimeRequest.getUser(), overtimeRequest.getApprover(),
                        overtimeRequest.getManagerApprovals() == null ? null
                                : overtimeRequest.getManagerApprovals().keySet())) {
            throw new NotFoundExceptionClass("Overtime id not found");
        }
        return OvertimeResponses.convertToResponseDTO(overtimeRequest);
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
}
