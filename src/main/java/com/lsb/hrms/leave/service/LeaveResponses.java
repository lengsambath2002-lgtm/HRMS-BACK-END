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
                        dto.setFullName(e.getKey().getFullName() != null ? e.getKey().getFullName() : e.getKey().getName());
                        dto.setDateTime(managerIdToActionDate.getOrDefault(e.getKey().getId(), fallbackApproved));
                        return dto;
                    })
                    .collect(Collectors.toList());

            List<ManagerApproveLineDTO> rejectedManagers = leave.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == LeaveStatus.REJECTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setFullName(e.getKey().getFullName() != null ? e.getKey().getFullName() : e.getKey().getName());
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
