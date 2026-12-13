package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.auth.dto.OtpConfirmRequest;
import com.kosign.bizweb_lms.device.model.DeviceSession;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import com.kosign.bizweb_lms.device.model.MultiDevice;
import com.kosign.bizweb_lms.device.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.dto.UserUpdateDto;
import com.kosign.bizweb_lms.employee.model.KosignUserDTO;
import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.model.UserRole;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.model.LeaveBalance;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import com.kosign.bizweb_lms.common.tenant.CompanySettings;

import com.kosign.bizweb_lms.common.security.JwtTokenUtils;
import com.kosign.bizweb_lms.common.exception.ForbiddenException;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.auth.service.LocalAuthService;
import com.kosign.bizweb_lms.common.util.DateUtils;
import com.kosign.bizweb_lms.auth.service.EmailService;
import com.kosign.bizweb_lms.org.service.FindLevelManager;

import java.util.Comparator;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final DepartmentRepository departmentRepository;
    private final HourSetRepository hourSetRepository;
    private final CompanySettings companySettings;
    private final OrganizationRepository organizationRepository;
    private final ManageUseRepository manageUseRepository;
    private final FindLevelManager findLevelManager;
    private final DeviceManagementRepository deviceRepository;
    private final EmailService emailService;

    private final JwtTokenUtils utils;
    @Autowired
    private HttpServletRequest request;

    @Autowired
    @org.springframework.context.annotation.Lazy
    private AccountAdminService accountAdminService;
    
    @Autowired
    private ApplicationContext applicationContext;

    @Scheduled(fixedRate = 86400000) // Run every 24 hours
    public void syncUsersDaily() {
//        syncUsers().subscribe();
    }

//    public Mono<Void> syncUsers() {
//        return apiService.syncKosignUsers()
//    }

    private static final Logger log = LoggerFactory.getLogger(UserService.class);


    /**
     * Company of the signed-in user. (CurrentCompany cannot be used here: it depends on this service.)
     */
    private String myOrgId() {
        User me = getLoggedInUser();
        if (me.getOrganization() == null || me.getOrganization().getId() == null) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Your account has no company.");
        }
        return me.getOrganization().getId();
    }

    /** Employee with this ID in the signed-in user's company, or "not found". */
    private User ownUserById(Long userId) {
        if (userId == null) throw new AuthException(HttpStatus.NOT_FOUND, "Employee not found.");
        return userRepository.findByOrganizationIdAndId(myOrgId(), userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
    }

    public UserRole getUserRole(String loginId, String organizationId) {
        Optional<User> optionalUser = userRepository.findByLoginIdAndOrganization_Id(loginId, organizationId);
        return optionalUser.map(user -> new UserRole(
                user.getRoles()
        )).orElse(null);
    }

    /** Roles of an employee of the signed-in user's company; another company's ID gives null (as "not found"). */
    public UserRole getUserRoleInMyCompany(String loginId, String organizationId) {
        String orgId = myOrgId();
        if (organizationId != null && !organizationId.equals(orgId)) {
            return null;
        }
        return getUserRole(loginId, orgId);
    }

    public List<String> getAllPositions(){
        return userRepository.findAllPositionsByOrganization(myOrgId());
    }

    public List<UserDto> updateRole(List<String> loginIds, Set<Role> roles) {

        User updatedBy = getLoggedInUser();
        LocalDate updateDate = LocalDate.now();

        // Only employees of the signed-in user's company.
        List<User> users = userRepository.findAllByLoginIdInAndOrganization_Id(loginIds, myOrgId());

        if (users.isEmpty()) {
            throw new NotFoundExceptionClass("User not found");
        }

        // The company must keep at least one active HR admin.
        if (roles == null || !roles.contains(Role.HR_ADMIN)) {
            java.util.Set<Long> changing = users.stream().map(User::getId).collect(java.util.stream.Collectors.toSet());
            boolean hrLeft = userRepository.findByOrganization_Id(myOrgId()).stream()
                    .filter(u -> !changing.contains(u.getId()))
                    .filter(u -> "Y".equalsIgnoreCase(u.getActiveStatus() == null ? "Y" : u.getActiveStatus()))
                    .anyMatch(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN));
            if (!hrLeft)
                throw new com.kosign.bizweb_lms.common.exception.AuthException(org.springframework.http.HttpStatus.BAD_REQUEST,
                        "The company needs at least one HR admin.");
        }

        // Update users
        for (User user : users) {
            user.setRoles(roles);
            user.setUpdatedBy(updatedBy);
            user.setUpdatedAt(updateDate);
        }

        // ✅ Save ALL users
        List<User> savedUsers = userRepository.saveAll(users);

        // ✅ Convert to DTO list

        return savedUsers.stream()
                .map(this::convertToDto)
                .toList();
    }


    public Page<UserDto> getUsersByOrganization(Pageable pageable) {
        User user = getLoggedInUser();
        Organization organization = user.getOrganization();
        Page<User> users = userRepository.findByOrganizationId(organization.getId(), pageable);
        return users.map(allUser -> {
            ManagerUserDto managerUserDto = new ManagerUserDto();
            managerUserDto.setUserId(allUser.getId());
            managerUserDto.setUserName(allUser.getName());
            managerUserDto.setLoginId(allUser.getLoginId());

            // Use buildManagerHierarchy to get all managers recursively
            List<ManagerDto> managerDtos = findLevelManager.getAllManagers(allUser);
            managerUserDto.setManagers(managerDtos);
            
            UserDto responseDTO = convertToDto(allUser);
            responseDTO.setManagerUserDto(managerUserDto);

            return responseDTO;
        });
//        return users.map(this::convertToDto);
    }

    public Page<UserDto> getUsersByDepartment(Long departmentId, Pageable pageable) {
        User user = getLoggedInUser();
        Organization organization = user.getOrganization();
        Page<User> users = userRepository.findByOrganizationIdAndDepartmentId(organization.getId(), departmentId, pageable);
        return users.map(allUser -> {
            ManagerUserDto managerUserDto = new ManagerUserDto();
            managerUserDto.setUserId(allUser.getId());
            managerUserDto.setUserName(allUser.getName());
            managerUserDto.setLoginId(allUser.getLoginId());

            // Use buildManagerHierarchy to get all managers recursively
            List<ManagerDto> managerDtos = findLevelManager.getAllManagers(allUser);
            managerUserDto.setManagers(managerDtos);
            
            UserDto responseDTO = convertToDto(allUser);
            responseDTO.setManagerUserDto(managerUserDto);

            return responseDTO;
        });
    }

    /**
     * Get all users by organization id (useInttId = org id, or login id to resolve to that user's org).
     * Only HR_ADMIN can call this (HR or HR+Manager). Manager-only role cannot access.
     */
    public List<UserDto> getAllUser(String useInttId) {
        User user = getLoggedInUser();
        if (!user.getRoles().contains(Role.HR_ADMIN)) {
            throw new ForbiddenException("Only users with HR role (or HR + Manager) can get all users.");
        }
        // The company in the path is ignored: always the signed-in user's own company.
        String organizationId = user.getOrganization() != null ? user.getOrganization().getId() : null;
        if (organizationId == null || organizationId.isBlank()) {
            return List.of();
        }
        List<User> users = userRepository.findByOrganizationIdAndActiveStatus(organizationId);
        return users.stream().map(allUser -> {
            ManagerUserDto managerUserDto = new ManagerUserDto();
            managerUserDto.setUserId(allUser.getId());
            managerUserDto.setUserName(allUser.getName());
            managerUserDto.setLoginId(allUser.getLoginId());

            List<ManagerDto> managerDtos = findLevelManager.getAllManagers(allUser);
            managerUserDto.setManagers(managerDtos);

            UserDto responseDTO = convertToDto(allUser);
            responseDTO.setManagerUserDto(managerUserDto);

            return responseDTO;
        }).collect(Collectors.toList());
    }

    private UserDto convertToDto(User user) {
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
        dto.setUpdatedBy(user.getUpdatedBy() != null? user.getUpdatedBy().getFullName() : null);
        dto.setUpdatedAd(user.getUpdatedAt());
        dto.setPhone(user.getPhone());
        dto.setProfilePhoto(user.getProfilePhoto());
        dto.setAvailableChecking(user.getAvailableChecking());
        dto.setActiveStatus(user.getActiveStatus());
        dto.setMultiDevices(user.getMultiDevices());
        return dto;
    }

    public User getLoggedInUser() {
        String token = request.getHeader("Authorization").substring(7);

        String loginId = utils.getUsernameFromToken(token);
        String orgId = utils.getUseInttIdFromToken(token);
        // The token names both the login ID and the company; use both so companies never mix.
        if (orgId != null && !orgId.isBlank()) {
            return userRepository.findByLoginIdAndOrganization_Id(loginId, orgId)
                    .orElseThrow(() -> new NotFoundExceptionClass("Logged-in user not found"));
        }
        return userRepository.findByLoginId(loginId)
                .orElseThrow(() -> new NotFoundExceptionClass("Logged-in user not found"));
    }

    public boolean isUserExist(String loginId) {
        return userRepository.findByLoginId(loginId).isPresent();
    }

    public Long getUserIdByLoginId(String loginId) {
        return userRepository.findByLoginId(loginId)
                .map(User::getId)
                .orElse(null);
    }

    @Transactional
    public User createUser(String loginId) {
        User user = new User();
        user.setLoginId(loginId);
        user = userRepository.save(user);
        initializeLeaveBalances(user);
        return user;
    }

    private void initializeLeaveBalances(User user) {
        List<LeaveType> leaveTypes = companySettings.leaveTypesFor(CompanySettings.orgOf(user));
        List<LeaveBalance> leaveBalances = leaveTypes.stream()
                .map(leaveType -> createLeaveBalance(user, leaveType))
                .toList();
        leaveBalanceRepository.saveAll(leaveBalances);
    }

    private LeaveBalance createLeaveBalance(User user, LeaveType leaveType) {
        return LeaveBalance.builder()
                .user(user)
                .leaveType(leaveType)
                .balanceDay(companySettings.defaultDays(CompanySettings.orgOf(user), leaveType))
                .year(DateUtils.getCurrentYear())
                .build();
    }

    @Transactional
    public UserDto updateUser(Long userId, UserUpdateDto userUpdateDto) {
        User adminUser = getLoggedInUser();
        User user = userRepository.findByOrganizationIdAndId(adminUser.getOrganization().getId(), userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        user.setName(userUpdateDto.getName());
        user.setFullName(userUpdateDto.getFullName());
        user.setEmail(userUpdateDto.getEmail());
        user.setPhone(userUpdateDto.getPhone());
        user.setPosition(userUpdateDto.getPosition());

        if (userUpdateDto.getDepartmentId() != null) {
            String orgId = adminUser.getOrganization().getId();
            Department department = departmentRepository.findById(userUpdateDto.getDepartmentId())
                    .filter(d -> d.getOrganization() != null && orgId.equals(d.getOrganization().getId()))
                    .orElseThrow(() -> new NotFoundExceptionClass("Department not found"));
            user.setDepartment(department);
        }
        if (userUpdateDto.getDefault_work_id() != null) {
            HourSet hourSet = hourSetRepository.findByIdAndOrgId(userUpdateDto.getDefault_work_id(), CompanySettings.orgOf(user)).orElseThrow(() -> new NotFoundExceptionClass("DefaultWorkHour_id not found"));

            user.setDefault_work_hour(hourSet);
        }

//        if (userUpdateDto.getPositionId() != null) {
//            Position position = positionRepository.findById(userUpdateDto.getPositionId())
//                    .orElseThrow(() -> new RuntimeException("Position not found"));
//            user.setPosition(position);
//        }

        User updatedUser = userRepository.save(user);
        return convertToDto(updatedUser);
    }

    /** Employee info for request handlers: only employees of the signed-in user's company. */
    public UserDto getOwnUserInfo(Long userId) {
        return toUserInfoDto(ownUserById(userId));
    }

    /**
     * Internal use (e.g. scheduled jobs that already work per company): no company check.
     * Request handlers must use {@link #getOwnUserInfo(Long)}.
     */
    public UserDto getUserInfo(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundExceptionClass("User not found"));
        return toUserInfoDto(user);
    }

    private UserDto toUserInfoDto(User user) {
        ManagerUserDto managerUserDto = new ManagerUserDto();
        managerUserDto.setUserId(user.getId());
        managerUserDto.setUserName(user.getName());
        managerUserDto.setLoginId(user.getLoginId());

        // Use buildManagerHierarchy to get all managers recursively
        List<ManagerDto> managerDtos = findLevelManager.getAllManagers(user);
        managerUserDto.setManagers(managerDtos);

        UserDto responseDTO = convertToDto(user);
        responseDTO.setManagerUserDto(managerUserDto);
        return responseDTO;
    }


    public void assignDefaultWorkHourToAllUsers(Long defaultWorkHourId) {
        String orgId = CompanySettings.orgOf(getLoggedInUser());
        HourSet defaultWorkHour = hourSetRepository.findByIdAndOrgId(defaultWorkHourId, orgId)
                .orElseThrow(() -> new NotFoundExceptionClass("DefaultWorkHour not found"));

        // Only the signed-in HR's own company.
        List<User> users = userRepository.findByOrganization_IdOrderByIdDesc(orgId);

        boolean allUsersHaveSameWorkHour = users.stream()
                .allMatch(user -> user.getDefault_work_hour() != null && user.getDefault_work_hour().equals(defaultWorkHour));

        if (allUsersHaveSameWorkHour) {
            throw new InternalServerErrorException("This work hour set is already assigned to all users.");
        }

        for (User user : users) {
            user.setDefault_work_hour(defaultWorkHour);
        }

        userRepository.saveAll(users);
    }


    public List<UserDto> getAllUserHasRole(Role role) {
        List<User> users = userRepository.findAllByRolesAndOrganization_Id(role, myOrgId());
        return users.stream().map(allUser -> {
            List<ManageUser> userManagers = manageUseRepository.findByUserId(allUser.getId());
            ManagerUserDto managerUserDto = new ManagerUserDto();
            managerUserDto.setUserId(allUser.getId());
            managerUserDto.setUserName(allUser.getName());
            managerUserDto.setLoginId(allUser.getLoginId());

            List<ManagerDto> managerDtos = new ArrayList<>();
            for (int i = 0; i < userManagers.size(); i++) {
                ManageUser userManager = userManagers.get(i);
                ManagerDto managerDto = new ManagerDto();
                managerDto.setManagerId(userManager.getManager().getId());
                managerDto.setManagerName(userManager.getManager().getName());
                managerDto.setLoginId(userManager.getManager().getLoginId());
                if (i == 0) {
                    managerDto.setRelationshipType("first-manager");
                } else if (i == userManagers.size() - 1) {
                    managerDto.setRelationshipType("second-manager");
                } else {
                    managerDto.setRelationshipType("other");
                }

                managerDtos.add(managerDto);
            }
            managerUserDto.setManagers(managerDtos);
            UserDto responseDTO = convertToDto(allUser);
            responseDTO.setManagerUserDto(managerUserDto);

            return responseDTO;
        }).collect(Collectors.toList());

    }

    public List<Role> getAllUniqueRoles() {
        return userRepository.findAllUniqueRolesByOrganization(myOrgId());
    }

    @Transactional
    public User insertUserApproved(KosignUserDTO kosignUser) throws Exception {
        log.info("Creating user for department code: {}", kosignUser.getDvsn_CD());

        // Always the signed-in admin's own company (no longer the hard-coded original company).
        String orgId = myOrgId();

        // Check for duplicates (login IDs are unique across companies)
        Optional<User> existingUserOpt = userRepository.findByLoginId(kosignUser.getUserId());

        if (existingUserOpt.isPresent()) {
            User existingUser = existingUserOpt.get();
            if (existingUser.getOrganization() == null || !orgId.equals(existingUser.getOrganization().getId())) {
                // Belongs to another company: never touch it.
                throw new AuthException(HttpStatus.CONFLICT, "This login ID is already in use.");
            }
            existingUser.setAvailableChecking(existingUser.getAvailableChecking());
            if (kosignUser.getActiveStatus().equalsIgnoreCase("Y")){
                existingUser.setActiveStatus("Y");
                log.warn("User already exists with loginId: {}. Updating status to Y.", kosignUser.getUserId());
            }else {
                existingUser.setActiveStatus("N");
                log.warn("User already exists with loginId: {}. Updating status to N.", kosignUser.getUserId());
            }
            return userRepository.save(existingUser);
        }

        User user = new User();

        Organization organization = organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found: " + orgId));

        Department department = departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(kosignUser.getDvsn_CD(), orgId)
                .orElseThrow(() -> new RuntimeException("Department not found for code: " + kosignUser.getDvsn_CD()));

        user.setLoginId(kosignUser.getUserId());
        user.setFullName(kosignUser.getFlnm());
        user.setActiveStatus(kosignUser.getActiveStatus());
        user.setName(kosignUser.getFlnm());
        user.setEmail(kosignUser.getEml());
        user.setPhone(kosignUser.getClph_NO());
        user.setProfilePhoto(kosignUser.getPrfl_PHTG());
        user.setPosition(kosignUser.getJbcl_NM());
        user.setOrganization(organization);
        user.setInternalId(kosignUser.getEmp_NO());
        user.setDepartment(department);
        user.setJobType("GENERAL MANAGEMENT".equals(department.getParentDepartmentCode()) ? "NON_SW" : "SW");
        user.setAvailableChecking("N");
        user.setMultiDevices(MultiDevice.OFF);

        // Parse date safely
        try {
            if (kosignUser.getEtr_DT() == null || kosignUser.getEtr_DT().isBlank()) {
                user.setHiredDate(null);  // or set a default date if needed
            } else {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
                user.setHiredDate(LocalDate.parse(kosignUser.getEtr_DT(), formatter));
            }
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid hire date format: " + kosignUser.getEtr_DT());
        }


        // Assign roles and save
        Set<Role> roles = new HashSet<>();
        String departmentName = user.getDepartment().getName();
        String user_manager = userRepository.findMangerId(user.getId());
        log.debug("Assigning roles for user: {}, Department: {}, Manager ID: {}",
                user.getLoginId(), departmentName, user_manager);

        if (user_manager != null && user_manager.equals(user.getLoginId())) {
            roles.add("HR".equalsIgnoreCase(departmentName) ? Role.HR_ADMIN : Role.MANAGER_ADMIN);
        } else {
            roles.add(Role.USER);
        }

        user.setRoles(roles);

        // Set default work hour before leave balance (leave balance logic may use it).  The company's own default schedule.
        if (user.getDefault_work_hour() == null) {
            HourSet defaultWorkHour = companySettings.defaultHourSet(CompanySettings.orgOf(user));
            user.setDefault_work_hour(defaultWorkHour);
            log.info("Assigned default work hour to user: {}", user.getFullName());
        }
        userRepository.save(user);

        // insert leave balance
        List<LeaveType> leaveTypes = companySettings.leaveTypesFor(CompanySettings.orgOf(user));
        int currentYear = DateUtils.getCurrentYear();

        for (LeaveType leaveType : leaveTypes) {
            leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, currentYear)
                    .orElseGet(() -> {
                        if (user.getDefault_work_hour() != null
                                && user.getDefault_work_hour().getWorkHourSet() != null
                                && WorkType.PART_TIME.equals(user.getDefault_work_hour().getWorkHourSet().getWorkType())) {
                            leaveType.setDefaultBalanceDay(12.0);
                        }
                        LeaveBalance balance = LeaveBalance.builder()
                                .user(user)
                                .leaveType(leaveType)
                                .year(currentYear)
                                .balanceDay(companySettings.defaultDays(CompanySettings.orgOf(user), leaveType))
                                .build();
                        return leaveBalanceRepository.save(balance);
                    });
        }

        return user;
    }


    @Transactional
    public void removeUserByUpdateActiveStatus(String loginId) {
        User user = userRepository.findByLoginIdAndOrganization_Id(loginId, myOrgId())
                .orElseThrow(() -> new NotFoundExceptionClass("User not found with loginId: " + loginId));
        user.setActiveStatus("N");
        user.setAvailableChecking("N");
        deviceRepository.deleteAllByUserId(user.getId());
        userRepository.save(user);
    }

    /**
     * Employee deletes their own sign-in after confirming the emailed code: the login is disabled
     * locally and the employee record is set inactive.
     */
    public ResponseEntity<?> deleteAuth(OtpConfirmRequest otpConfirmRequest) {
        try {
            accountAdminService.deleteOwnAuth(otpConfirmRequest.getUserId(), otpConfirmRequest.getUseInttId(), otpConfirmRequest.getOtpCode());
        } catch (AuthException e) {
            log.info("Delete auth refused for user {}: {}", otpConfirmRequest.getUserId(), e.getMessage());
            String message = e.getMessage() == null ? "Auth deletion failed" : e.getMessage().replace("\\", "\\\\").replace("\"", "\\\"");
            return ResponseEntity.status(e.getStatus()).body("{\"message\":\"" + message + "\"}");
        }
        UserService userServiceProxy = applicationContext.getBean(UserService.class);
        userServiceProxy.removeUserByUpdateActiveStatus(otpConfirmRequest.getUserId());
        return ResponseEntity.ok("true");
    }

    @Transactional
    public User updateAvailableChecking(Long userId, String availableChecking) throws Exception {
        User user = ownUserById(userId);
        
        // Normalize input: handle Y/y/N/n
        String normalizedValue = normalizeAvailableChecking(availableChecking);
        
        // If setting available checking to "N", deactivate all active devices
//        if ("Y".equals(normalizedValue)) {
//            boolean hasActiveDevice   = deviceRepository.existsByUserIdAndStatus(user.getId(), DeviceStatus.ACTIVE);
//            if (hasActiveDevice) {
//                // Find all active devices for this user and set them to INACTIVE
//                List<DeviceSession> activeDevices = deviceRepository.findAllByUserId(user.getId())
//                        .stream()
//                        .filter(device -> device.getStatus() == DeviceStatus.ACTIVE)
//                        .toList();
//
//                for (DeviceSession device : activeDevices) {
//                    device.setStatus(DeviceStatus.INACTIVE);
//                    deviceRepository.save(device);
//                }
//
//                log.info("Set {} active device(s) to INACTIVE for user {} when available checking set to N",
//                        activeDevices.size(), user.getLoginId());
//            }
//        }
        
        user.setAvailableChecking(normalizedValue);
        return userRepository.save(user);
    }
    
    /**
     * Normalizes available checking input to handle Y/y/N/n cases
     * @param input The input string (Y, y, N, n)
     * @return Normalized value (Y or N) - stored exactly as Y or N in database
     * @throws IllegalArgumentException if input is not valid
     */
    private String normalizeAvailableChecking(String input) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException("Available checking value cannot be null or empty");
        }
        
        String normalized = input.trim().toUpperCase();

        return switch (normalized) {
            case "Y" -> "Y";
            case "N" -> "N";
            default -> throw new IllegalArgumentException("Invalid available checking value. Must be Y, y, N, or n");
        };
    }

    public UserDto updateMultiDevice(Long userId, MultiDevice multiDevice) throws Exception {
        User user = ownUserById(userId);

        user.setMultiDevices(multiDevice);
        
        // If setting multi-device to OFF, deactivate all pending devices
        if (multiDevice == MultiDevice.ON) {
            List<DeviceSession> pendingDevices = deviceRepository.findAllByUserId(userId)
                    .stream()
                    .filter(device -> device.getStatus() == DeviceStatus.PENDING || device.getStatus() == DeviceStatus.INACTIVE)
                    .toList();
            
            for (DeviceSession device : pendingDevices) {
                device.setStatus(DeviceStatus.ACTIVE);
                deviceRepository.save(device);
            }
            
            log.info("Activated {} pending device(s) for user {} when multi-device set to ON", 
                    pendingDevices.size(), user.getLoginId());
        } else if (multiDevice == MultiDevice.OFF) {

            // Find the device with the most recent createdAt date
            List<DeviceSession> allDevices = deviceRepository.findAllByUserId(userId);
            DeviceSession keepDevice = allDevices.stream()
                    .max(Comparator.comparing(DeviceSession::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                    .orElse(null);

            if (keepDevice != null) {
                keepDevice.setStatus(DeviceStatus.ACTIVE);
                deviceRepository.save(keepDevice);

                List<DeviceSession> toRemove = allDevices.stream()
                        .filter(d -> !d.getId().equals(keepDevice.getId()))
                        .toList();
                if (!toRemove.isEmpty()) {
                    deviceRepository.deleteAll(toRemove);
                    log.info("Multi-device OFF: kept device (last createdAt), removed {} other device(s) for user {}", toRemove.size(), userId);
                }
            }
        }

        User updatedUser = userRepository.save(user);

        // Send email to user about multi-device setting change
        try {
            String to = (updatedUser.getEmail() != null && !updatedUser.getEmail().isBlank())
                    ? updatedUser.getEmail()
                    : null;
            String subject = "[CO-HR] Multi-device setting updated to " + multiDevice;
            Map<String, Object> model = new HashMap<>();
            model.put("userFullName", updatedUser.getFullName());
            model.put("multiDevice", multiDevice.name());
            emailService.sendHtmlEmail(to, subject, "email/multi-device-setting-changed", model);
        } catch (Exception e) {
            log.warn("Failed to send multi-device setting email to user {}: {}", userId, e.getMessage());
        }

        return convertToDto(updatedUser);
    }
}
