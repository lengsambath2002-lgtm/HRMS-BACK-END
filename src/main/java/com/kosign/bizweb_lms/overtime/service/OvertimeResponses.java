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
}
