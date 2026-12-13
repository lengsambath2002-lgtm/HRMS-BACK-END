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

/** Read-only lists and lookups of overtime requests. */
@Service
@RequiredArgsConstructor
public class OvertimeQueryService {

    private final OverTimeRequestRepository overTimeRequestRepository;
    private final UserService userService;
    private final DepartmentRepository departmentRepository;
    private final CurrentCompany currentCompany;
    private final OvertimeRules overtimeRules;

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

    public List<OverTimeResponseDto> getOverTimeByYearWithUserLogin(int year) {
        User user = userService.getLoggedInUser();
        List<Overtime> overtimeRequests = overTimeRequestRepository.findByUser(user);

        List<Overtime> filterOvertimeyear = overtimeRequests.stream()
                .filter(overtimeRequest -> overtimeRequest.getRequestDate().getYear() == year)
                .toList();

        return filterOvertimeyear.stream()
                .map(OvertimeResponses::convertToResponseDTO)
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
                .map(OvertimeResponses::convertToResponseDTO)
                .collect(Collectors.toList());

    }

    public OverTimeResponseDto getLoggedInUserOvertimeRequestsByOverTimeId(Long overTimeRequestId) {
        Overtime overtimeRequest = overTimeRequestRepository.findById(overTimeRequestId)
                .orElseThrow(() -> new NotFoundExceptionClass("Overtime id not found"));
        // Requests of other companies look like they do not exist
        if (!currentCompany.owns(overtimeRequest.getUser())) {
            throw new NotFoundExceptionClass("Overtime id not found");
        }
        return OvertimeResponses.convertToResponseDTO(overtimeRequest);
    }
}
