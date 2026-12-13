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

/** Builds the API response for a leave request (with its approval history). */
@Component
@RequiredArgsConstructor
public class LeaveResponses {

    private final LeaveHistoryRepository leaveHistoryRepository;

    LeaveResponseDTO convertToResponseDTO(Leave leave) {
        LeaveResponseDTO responseDTO = new LeaveResponseDTO();
        responseDTO.setId(leave.getId());

        // Convert full User to UserDto for the requester (with manager hierarchy for
        // main user)
        responseDTO.setUser(DtoConverter.convertUserToUserDTO(leave.getUser(), true)); // true = include manager
                                                                                       // hierarchy

        responseDTO.setLeaveTypeId(leave.getLeaveType().getId());
        responseDTO.setStartDate(leave.getStartDate());
        responseDTO.setEndDate(leave.getEndDate());
        responseDTO.setReason(leave.getReason());
        responseDTO.setStatus(leave.getStatus().toString());
        responseDTO.setAppliedDate(leave.getAppliedDate());
        responseDTO.setStartShift(leave.getStartShift());
        responseDTO.setStartShiftName(leave.getStartShift().toString());
        responseDTO.setEndShift(leave.getEndShift());
        responseDTO.setEndShiftName(leave.getEndShift().toString());
        responseDTO.setWorkDayFraction(leave.getWorkDayFraction());
        responseDTO.setFile(leave.getFile());

        // Include manager approval/rejection with date per manager (from leave_history when they acted)
        if (leave.getManagerApprovals() != null && !leave.getManagerApprovals().isEmpty()) {
            Map<Long, LocalDate> managerIdToActionDate = new HashMap<>();
            List<LeaveHistory> histories = leaveHistoryRepository.findByLeaveOrderByModificationTimestampDesc(leave);
            for (LeaveHistory h : histories) {
                if (h.getModifiedBy() != null && h.getModifiedBy().getId() != null) {
                    managerIdToActionDate.putIfAbsent(h.getModifiedBy().getId(),
                            h.getModificationTimestamp().toLocalDate());
                }
            }
            LocalDate fallbackApproved = leave.getApprovedDate() != null ? leave.getApprovedDate()
                    : (leave.getUpdatedAt() != null ? leave.getUpdatedAt().toLocalDate() : null);
            LocalDate fallbackRejected = leave.getRejectedDate() != null ? leave.getRejectedDate()
                    : (leave.getUpdatedAt() != null ? leave.getUpdatedAt().toLocalDate() : null);

            List<ManagerApproveLineDTO> approvedManagers = leave.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == LeaveStatus.ACCEPTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(managerIdToActionDate.getOrDefault(e.getKey().getId(), fallbackApproved));
                        return dto;
                    })
                    .collect(Collectors.toList());

            List<ManagerApproveLineDTO> rejectedManagers = leave.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == LeaveStatus.REJECTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setDateTime(managerIdToActionDate.getOrDefault(e.getKey().getId(), fallbackRejected));
                        return dto;
                    })
                    .collect(Collectors.toList());
            responseDTO.setManagerApproved(approvedManagers);
            responseDTO.setManagerRejected(rejectedManagers);
        }
        // Convert approvers to lightweight UserDto objects (without manager hierarchy
        // for performance)
        if (leave.getApprover() != null) {
            List<UserDto> approverDtos = leave.getApprover().stream()
                    .map(user -> DtoConverter.convertUserToUserDTO(user, false)) // false = no manager hierarchy
                    .collect(Collectors.toList());
            responseDTO.setApprover(approverDtos);
        }

        // Convert referrer to lightweight UserDto object (without manager hierarchy for
        // performance)
        if (leave.getReferrers() != null) {
            responseDTO.setReferrers(DtoConverter.convertUserToUserDTO(leave.getReferrers(), false)); // false = no
                                                                                                      // manager
                                                                                                      // hierarchy
        }

        responseDTO.setCreatedAt(leave.getCreatedAt());
        responseDTO.setUpdatedAt(leave.getUpdatedAt());
        return responseDTO;
    }
}
