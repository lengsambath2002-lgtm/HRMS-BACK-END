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

/** Builds the API response for an overtime request. */
public final class OvertimeResponses {

    private OvertimeResponses() {}

    static OverTimeResponseDto convertToResponseDTO(Overtime overtimeRequest) {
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
                        dto.setFullName(e.getKey().getFullName() != null ? e.getKey().getFullName() : e.getKey().getName());
                        dto.setDateTime(overtimeRequest.getApprovedDate());
                        return dto;
                    })
                    .collect(Collectors.toList());

            List<ManagerApproveLineDTO> rejectedManagers = overtimeRequest.getManagerApprovals().entrySet().stream()
                    .filter(e -> e.getValue() == OverTimeStatus.REJECTED)
                    .map(e -> {
                        ManagerApproveLineDTO dto = new ManagerApproveLineDTO();
                        dto.setLoginId(e.getKey().getLoginId());
                        dto.setFullName(e.getKey().getFullName() != null ? e.getKey().getFullName() : e.getKey().getName());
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
}
