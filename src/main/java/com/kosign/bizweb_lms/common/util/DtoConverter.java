package com.kosign.bizweb_lms.common.util;

import com.kosign.bizweb_lms.org.service.FindLevelManager;

import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DtoConverter {

    private static ManageUseRepository manageUseRepository;
    private static FindLevelManager findLevelManager;

    @Autowired
    public void setManageUseRepository(ManageUseRepository manageUseRepository) {
        DtoConverter.manageUseRepository = manageUseRepository;
    }

    @Autowired
    public void setFindLevelManager(FindLevelManager findLevelManager) {
        DtoConverter.findLevelManager = findLevelManager;
    }

    public static UserDto convertUserToUserDTO(User user) {
        return convertUserToUserDTO(user, false);
    }

    public static UserDto convertUserToUserDTO(User user, boolean includeManagerHierarchy) {
        UserDto dto = new UserDto();
        dto.setId(user.getId());
        dto.setName(user.getName());
        dto.setFullName(user.getFullName());
        dto.setEmail(user.getEmail());
        dto.setInternal_id(user.getInternalId());
        dto.setEtrDT(String.valueOf(user.getHiredDate()));
        dto.setDepartment(user.getDepartment() != null ? user.getDepartment() : null);
        dto.setPosition(user.getPosition());
        dto.setJobType(user.getJobType() != null ? user.getJobType() : null);
        dto.setDefaultWorkHour(user.getDefault_work_hour());
        dto.setLoginId(user.getLoginId());
        dto.setRole(user.getRoles());
        dto.setPhone(user.getPhone());
        dto.setProfilePhoto(user.getProfilePhoto());
        dto.setUpdatedBy(user.getUpdatedBy() != null? user.getUpdatedBy().getFullName() : null);
        dto.setUpdatedAd(user.getUpdatedAt());
        dto.setAvailableChecking(user.getAvailableChecking());
        dto.setActiveStatus(user.getActiveStatus());
        dto.setMultiDevices(user.getMultiDevices());
        
        // Only add managerUserDto if explicitly requested and dependencies are available
        if (includeManagerHierarchy && manageUseRepository != null && findLevelManager != null) {
            try {
                ManagerUserDto managerUserDto = new ManagerUserDto();
                managerUserDto.setUserId(user.getId());
                managerUserDto.setUserName(user.getName());
                managerUserDto.setLoginId(user.getLoginId());
                
                List<ManagerDto> managerDtos = findLevelManager.getAllManagers(user);
                managerUserDto.setManagers(managerDtos);
                
                dto.setManagerUserDto(managerUserDto);
            } catch (Exception e) {
                // If there's an error building manager hierarchy, set to null
                dto.setManagerUserDto(null);
            }
        } else {
            // Don't include manager hierarchy for performance
            dto.setManagerUserDto(null);
        }
        
        return dto;
    }
}
