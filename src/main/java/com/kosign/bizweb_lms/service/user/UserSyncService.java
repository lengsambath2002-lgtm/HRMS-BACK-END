package com.kosign.bizweb_lms.service.user;

import com.kosign.bizweb_lms.tenant.CompanySettings;

import com.kosign.bizweb_lms.service.auth.LocalAuthService;
import com.kosign.bizweb_lms.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.model.*;
import com.kosign.bizweb_lms.model.status.JobType;
import com.kosign.bizweb_lms.model.status.Role;
import com.kosign.bizweb_lms.repository.*;
import com.kosign.bizweb_lms.utils.DateUtils;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserSyncService {

    static final String ORGANIZATION_ID = "UTLZ_590";
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final HourSetRepository hourSetRepository;
    private final CompanySettings companySettings;
    static final Logger log = LoggerFactory.getLogger(UserSyncService.class);
    @Value("${app.default-work-hour-id:3}")
    private Long defaultWorkHourId;
    
    private final LocalAuthService localAuthService;

    /**
     * Employee data now lives only in HRMS. "Sync" makes sure every employee has a login account
     * (approved, no password yet) and returns how many were created.
     */
    public int syncLocalAccounts() {
        int created = localAuthService.provisionMissingAccounts();
        log.info("Local account sync: {} account(s) created", created);
        return created;
    }

    public void updateUser(User user, KosignUserDTO kosignUser, Organization organization) {
        setCommonUserData(user, kosignUser, organization);
        userRepository.save(user);
    }

    public void setCommonUserData(User user, KosignUserDTO kosignUser, Organization organization) {
        Department department = departmentRepository.findByDepartmentCode(kosignUser.getDvsn_CD())
                .orElseThrow(() -> new RuntimeException("Department not found: " + kosignUser.getDvsn_CD()));


        user.setBizplayId(kosignUser.getUserId());
        user.setFullName(kosignUser.getFlnm());
        user.setName(kosignUser.getFlnm());
        user.setEmail(kosignUser.getEml());
        user.setPhone(kosignUser.getClph_NO());
        user.setProfilePhoto(kosignUser.getPrfl_PHTG());
        user.setPosition(kosignUser.getJbcl_NM());
        user.setOrganization(organization);
        user.setDepartment(department);
        user.setInternalId(kosignUser.getEmp_NO());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
        String etrDate = kosignUser.getEtr_DT();
        if (etrDate != null && !etrDate.trim().isEmpty() && !"null".equalsIgnoreCase(etrDate.trim())) {
            user.setHiredDate(LocalDate.parse(etrDate, formatter));
        } else {
            user.setHiredDate(null);
        }
        if (department.getParentDepartmentCode().equals("GENERAL MANAGEMENT")){
            user.setJobType(JobType.NON_SW);
        }
        user.setJobType(JobType.SW);
        try{
            if (kosignUser.getStatus().equalsIgnoreCase("NEW")){
                user.setActiveStatus("N");
            }else {
                user.setActiveStatus("Y");
            }
        }catch (Exception e){
            throw new InternalServerErrorException("Failed to remove user.");
        }
    }

    public void assignRoles(User user) {
        Set<Role> roles = new HashSet<>();
        String departmentName = user.getDepartment().getName();
        String user_manager = userRepository.findMangerId(user.getId());
        // Fetch manager ID using department ID instead of name
        String managerId = userRepository.findHrIdOrManagerIdByDepartmentName(user.getDepartment().getName());
        log.debug("Assigning roles for user: {}, Department: {}, Manager ID: {}",
                user.getBizplayId(), departmentName, user_manager);

        if (user_manager != null && user_manager.equals(user.getBizplayId())) {
            roles.add("HR".equalsIgnoreCase(departmentName) ? Role.HR_ADMIN : Role.MANAGER_ADMIN);
        } else {
            roles.add(Role.USER);
        }

        user.setRoles(roles);
        log.info("Assigned roles for {}: {}", user.getBizplayId(), roles);
    }

    public void initializeLeaveBalances(User user) {
        List<LeaveType> leaveTypes = companySettings.leaveTypesFor(CompanySettings.orgOf(user));
        int currentYear = DateUtils.getCurrentYear();

        for (LeaveType leaveType : leaveTypes) {
            leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, currentYear)
                    .orElseGet(() -> {
                        LeaveBalance balance = LeaveBalance.builder()
                                .user(user)
                                .leaveType(leaveType)
                                .year(currentYear)
                                .balanceDay(companySettings.defaultDays(CompanySettings.orgOf(user), leaveType))
                                .build();
                        return leaveBalanceRepository.save(balance);
                    });
        }
    }

    public void getDefaultWorkHour(User user) {
        if (user.getDefault_work_hour() == null) {
            HourSet defaultWorkHour = companySettings.defaultHourSet(CompanySettings.orgOf(user));
            user.setDefault_work_hour(defaultWorkHour);
            userRepository.save(user);
            log.info("Assigned default work hour to user: {}", user.getFullName());
        }
    }
}
