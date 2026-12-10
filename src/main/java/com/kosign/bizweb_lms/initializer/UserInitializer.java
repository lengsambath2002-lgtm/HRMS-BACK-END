package com.kosign.bizweb_lms.initializer;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.kosign.bizweb_lms.model.*;
import com.kosign.bizweb_lms.model.status.Role;
import com.kosign.bizweb_lms.repository.*;
import com.kosign.bizweb_lms.service.user.UserPasswordService;
import com.kosign.bizweb_lms.utils.DateUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.auth.UserRecord.CreateRequest;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


//@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class UserInitializer {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final OrganizationRepository organizationRepository;
    private final UserPasswordService userPasswordService;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;
    private final UserPasswordRepository userPasswordRepository;
    private static final String JSON_FILE_PATH = "users.json";

    @PostConstruct
    public void initializeUsers() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        File jsonFile = new ClassPathResource(JSON_FILE_PATH).getFile();

        try {
            JsonNode rootNode = objectMapper.readTree(jsonFile);
            JsonNode usersNode = rootNode.path("payload").path("user");

            for (JsonNode userNode : usersNode) {
                Organization organization = organizationRepository.findById("UTLZ_590").orElse(null);
                User user = userRepository.findByBizplayIdAndOrganization(userNode.path("userId").asText(), organization).orElse(new User());
                updateUserFromJson(organization, user, userNode);
                userRepository.save(user);
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void updateUserFromJson(Organization organization, User user, JsonNode userNode) {

       Set<Role> roles = new HashSet<>();

        user.setBizplayId(userNode.path("userId").asText());
        user.setName(userNode.path("flnm").asText());
        user.setFullName(userNode.path("flnm").asText());
        user.setEmail(userNode.path("eml").asText());
        user.setPhone(userNode.path("clph_NO").asText());
        user.setProfilePhoto(userNode.path("prfl_PHTG").asText());
        user.setPosition(userNode.path("jbcl_NM").asText());
        user.setOrganization(organization);
        if (user.getDepartment() != null && user.getBizplayId() != null) {
            String managerId = userRepository.findHrIdOrManagerIdByDepartmentName(user.getDepartment().getName());
            System.out.println(managerId + "managerId");
            if (managerId != null && managerId.equals(user.getBizplayId()) || user.getDepartment().getName().equals("KOSIGN")) {
                roles.add(Role.MANAGER_ADMIN);
            }
            if  (managerId != null && managerId.equals(user.getBizplayId()) && user.getDepartment().getName().equals("HR")) {
                roles.add(Role.HR_ADMIN);
            }
        }
        String departmentCode = userNode.path("dvsn_CD").asText();

        Department department = departmentRepository.findByDepartmentCode(departmentCode).orElse(null);
        user.setDepartment(department);
        List<LeaveType> leaveTypes = leaveTypeRepository.findAll();

        userRepository.save(user);

        for (LeaveType leaveType : leaveTypes) {
            LeaveBalance leaveBalance = leaveBalanceRepository.findByUserAndLeaveTypeAndYear(user, leaveType, DateUtils.getCurrentYear())
                    .orElse(LeaveBalance.builder()
                            .year(DateUtils.getCurrentYear())
                            .leaveType(leaveType)
                            .balanceDay(leaveType.getDefaultBalanceDay())
                            .user(user)
                            .build());
            leaveBalanceRepository.save(leaveBalance);
        }


        // update password
        String passwordHash = bCryptPasswordEncoder.encode("000000");
        UserPassword userPassword = userPasswordService.getLatestUserPasswordByUserId(user.getId()).orElse(

                UserPassword.builder()
                        .userId(user.getId())
                        .passwordHash(passwordHash)
                        .build()
        );

        userPasswordRepository.save(userPassword);
        // update password

//        if (user.getWorkHour() == null){
//            WorkHour workHour = new WorkHour();
//            workHour.setUserId(user.getId());
//            workHourRepository.save(workHour);
//        }



        createOrGetFirebaseUser(user.getEmail(), "000000");


    }

    private UserRecord createOrGetFirebaseUser(String email, String password) {
        try {
            return FirebaseAuth.getInstance().getUserByEmail(email);
        } catch (FirebaseAuthException e) {
            System.out.println(e.getErrorCode());
            if (e.getErrorCode().toString().equals("NOT_FOUND")) {
                try {
                    CreateRequest request = new CreateRequest()
                            .setEmail(email)
                            .setPassword(password)
                            .setEmailVerified(false)
                            .setDisabled(false);
                    return FirebaseAuth.getInstance().createUser(request);
                } catch (FirebaseAuthException createException) {
                    throw new RuntimeException("Error creating Firebase user", createException);
                }
            } else {
                throw new RuntimeException("Error getting Firebase user", e);
            }
        }
    }


}
