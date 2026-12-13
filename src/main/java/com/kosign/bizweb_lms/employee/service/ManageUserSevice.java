package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;

import com.kosign.bizweb_lms.employee.dto.ManageUserSummary;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.org.model.AssignManagerLevelRequest;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.device.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import com.kosign.bizweb_lms.org.service.FindLevelManager;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ManageUserSevice {

    private final ManageUseRepository manageUseRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final DepartmentRepository departmentRepository;
    private final DeviceManagementRepository deviceRepository;
    private final FindLevelManager findLevelManager;
    private final CurrentCompany currentCompany;

    public List<ManagerDto> getApprovalChain(User user) {
        return manageUseRepository.findByUserAndEnabledTrueOrderByManagerLevelAsc(user)
                .stream()
                .map(mu -> new ManagerDto(
                        mu.getManager().getId(),
                        mu.getManager().getName(),
                        mu.getManager().getLoginId(),
                        mu.getManagerLevel(),
                        "LEVEL-" + mu.getManagerLevel()
                ))
                .toList();
    }

    private void disableAllManagers(User user) {
        manageUseRepository.findByUserAndManagerEnabled(user)
                .forEach(mu -> mu.setEnabled(false));
    }

    private void deleteAllManagers(User user) {
        List<ManageUser> allManagers = manageUseRepository.findAllByUserId(user.getId());
        manageUseRepository.deleteAll(allManagers);
    }

    private void validateDuplicateAssignments(
            List<AssignManagerLevelRequest> requests
    ) {
        Set<Integer> levels = new HashSet<>();
        Set<String> managers = new HashSet<>();

        for (AssignManagerLevelRequest req : requests) {

            if (!levels.add(req.getLevel())) {
                throw new IllegalArgumentException(
                        "Duplicate manager level: " + req.getLevel()
                );
            }

            if (!managers.add(req.getManagerLoginId())) {
                throw new IllegalArgumentException(
                        "Manager " + req.getManagerLoginId() +
                                " cannot be assigned multiple times"
                );
            }
        }
    }


    @Transactional
    public List<ManagerUserDto> assignManagers(
            List<String> loginIds,
            List<AssignManagerLevelRequest> requests
    ) throws Exception {
        List<User> users = userRepository.findAllByLoginIdInAndOrganization_Id(loginIds, currentCompany.id());

        if (users.isEmpty()) {
            throw new NotFoundExceptionClass("User not found");
        }

        // If no requests → delete all managers for ALL users
        if (requests == null || requests.isEmpty()) {
            for (User user : users) {
                deleteAllManagers(user);
            }
            return getUserWithManagersDto(loginIds);
        }

        // 🔐 Validate duplicate levels
        validateDuplicateAssignments(requests);

        // 🔐 Load and validate managers ONCE
        Map<String, User> managerMap = new HashMap<>();
        for (AssignManagerLevelRequest req : requests) {
            User manager = currentCompany.ownUserByLoginId(req.getManagerLoginId())
                    .orElseThrow(() -> new NotFoundExceptionClass("Manager not found"));

            if (!manager.getRoles().contains(Role.MANAGER_ADMIN)) {
                throw new IllegalArgumentException(
                        "User " + req.getManagerLoginId() + " is not MANAGER ADMIN"
                );
            }
            managerMap.put(req.getManagerLoginId(), manager);
        }

        // 🔁 Process EACH user independently
        for (User user : users) {

            List<ManageUser> existing =
                    manageUseRepository.findByUserId(user.getId());

            Map<Integer, ManageUser> levelMap = existing.stream()
                    .filter(ManageUser::getEnabled)
                    .collect(Collectors.toMap(
                            ManageUser::getManagerLevel,
                            mu -> mu,
                            (a, b) -> a
                    ));

            Set<Integer> requestedLevels = new HashSet<>();

            for (AssignManagerLevelRequest req : requests) {
                requestedLevels.add(req.getLevel());

                User manager = managerMap.get(req.getManagerLoginId());

                // 🔁 Replace manager at same level
                ManageUser existingAtLevel = levelMap.get(req.getLevel());
                if (existingAtLevel != null &&
                        !existingAtLevel.getManager().getId().equals(manager.getId())) {

                    existingAtLevel.setEnabled(false);
                    manageUseRepository.save(existingAtLevel);
                }

                // 🔄 Reactivate if exists
                ManageUser assignment = existing.stream()
                        .filter(mu ->
                                mu.getManager().getId().equals(manager.getId()) &&
                                        mu.getManagerLevel().equals(req.getLevel()))
                        .findFirst()
                        .orElse(null);

                if (assignment != null) {
                    assignment.setEnabled(true);
                    manageUseRepository.save(assignment);
                } else {
                    ManageUser mu = new ManageUser();
                    mu.setUser(user);
                    mu.setManager(manager);
                    mu.setManagerLevel(req.getLevel());
                    mu.setRelationshipType("Manager-"+req.getLevel());
                    mu.setEnabled(true);
                    manageUseRepository.save(mu);
                }
            }

            // ❌ Disable removed levels PER USER
            existing.stream()
                    .filter(ManageUser::getEnabled)
                    .filter(mu -> !requestedLevels.contains(mu.getManagerLevel()))
                    .forEach(mu -> mu.setEnabled(false));
        }

        return getUserWithManagersDto(loginIds);
    }

    @Transactional
    public List<ManagerUserDto> updateAssignManagers(List<String> loginIds, List<AssignManagerLevelRequest> requests) throws Exception {
        // 1️⃣ Load all users
        List<User> users = userRepository.findAllByLoginIdInAndOrganization_Id(loginIds, currentCompany.id());
        if (users.isEmpty()) {
            throw new NotFoundExceptionClass("No users found for given IDs");
        }

        // 2️⃣ Handle empty request → delete all managers for all users
        if (requests == null || requests.isEmpty()) {
            for (User user : users) {
                deleteAllManagers(user);
            }
            return getUserWithManagersDto(loginIds);
        }

        // 3️⃣ Validate duplicates in request
        validateDuplicateAssignments(requests);

        // 4️⃣ Preload managers once
        Map<String, User> managerMap = new HashMap<>();
        for (AssignManagerLevelRequest req : requests) {
            User manager = currentCompany.ownUserByLoginId(req.getManagerLoginId())
                    .orElseThrow(() -> new NotFoundExceptionClass(
                            "Manager not found: " + req.getManagerLoginId()));

            if (!manager.getRoles().contains(Role.MANAGER_ADMIN)) {
                throw new IllegalArgumentException(
                        "User " + req.getManagerLoginId() + " is not MANAGER ADMIN"
                );
            }
            managerMap.put(req.getManagerLoginId(), manager);
        }

        // 5️⃣ Process each user independently
        for (User user : users) {

            List<ManageUser> existingAssignments =
                    manageUseRepository.findByUserId(user.getId());

            Map<Integer, ManageUser> levelMap = existingAssignments.stream()
                    .filter(ManageUser::getEnabled)
                    .collect(Collectors.toMap(
                            ManageUser::getManagerLevel,
                            mu -> mu,
                            (a, b) -> a
                    ));

            Set<Integer> requestedLevels = new HashSet<>();

            for (AssignManagerLevelRequest req : requests) {
                requestedLevels.add(req.getLevel());

                User manager = managerMap.get(req.getManagerLoginId());

                // 🔁 Replace manager at same level
                ManageUser existingAtLevel = levelMap.get(req.getLevel());
                if (existingAtLevel != null &&
                        !existingAtLevel.getManager().getId().equals(manager.getId())) {

                    existingAtLevel.setEnabled(false);
                }

                // 🔄 Reactivate or add assignment
                ManageUser assignment = existingAssignments.stream()
                        .filter(mu ->
                                mu.getManager().getId().equals(manager.getId()) &&
                                        mu.getManagerLevel().equals(req.getLevel()))
                        .findFirst()
                        .orElse(null);

                if (assignment != null) {
                    assignment.setEnabled(true);
                } else {
                    ManageUser mu = new ManageUser();
                    mu.setUser(user);
                    mu.setManager(manager);
                    mu.setManagerLevel(req.getLevel());
                    mu.setRelationshipType("Manager-"+req.getLevel());
                    mu.setEnabled(true);
                    existingAssignments.add(mu);
                }
            }

            // ❌ Disable levels removed by HR
            existingAssignments.stream()
                    .filter(ManageUser::getEnabled)
                    .filter(mu -> !requestedLevels.contains(mu.getManagerLevel()))
                    .forEach(mu -> mu.setEnabled(false));

            // 6️⃣ Save all changes for this user
            manageUseRepository.saveAll(existingAssignments);
        }

        return getUserWithManagersDto(loginIds);
    }
    /**
     * Update specific manager (first manager and second manager)
     */
    @Transactional
    public void updateSpecificManagersByIndex(Long userId, List<Long> updatedManagerIds) {
        // Employee and managers must all be in the signed-in user's company.
        User user = currentCompany.ownUser(userId);

        // Mark exiting manager assigment as disabled
        List<ManageUser> existingManagers = manageUseRepository.findByUserId(user.getId());
        for (ManageUser manager : existingManagers) {
            manager.setEnabled(false);
            manager.setRelationshipType(null);
            manageUseRepository.save(manager);
        }

        // Limit the number of managers to process (first two)
        int managersToProcess = Math.min(updatedManagerIds.size(), 2);

        // Iterate through the managers to assign
        for (int i = 0; i < managersToProcess; i++) {
            Long managerId = updatedManagerIds.get(i);

            // Determine relationship type based on index
            String relationshipType = (i == 0) ? "first-manager" : "second-manager";

            // Check if managerId is null
            if (managerId == null){
                // Find and disable existing manager assignment for this index
                Optional<ManageUser> existingAssignment = existingManagers.stream()
                        .filter(m -> relationshipType.equals(m.getRelationshipType()))
                        .findFirst();

                existingAssignment.ifPresent(assignment -> {
                    assignment.setEnabled(false);
                    assignment.setRelationshipType(null);
                    manageUseRepository.save(assignment);
                });
                continue;
            }

            // Find the manager
            User manager = userRepository.findById(managerId)
                    .filter(currentCompany::owns)
                    .orElseThrow(() -> new NotFoundExceptionClass("Manager not found"));

            // Validate that the user has MANAGER_ADMIN role
            if (manager.getRoles() == null || !manager.getRoles().contains(Role.MANAGER_ADMIN)) {
                throw new IllegalArgumentException("User with id '" + managerId + "' does not have MANAGER_ADMIN role and cannot be assigned as a manager");
            }

            // Check if this manager is already assigned
            ManageUser existingManagerAssignment =
                    manageUseRepository.findByUserIdAndManagerId(userId, managerId);

            if (existingManagerAssignment != null) {
                // Reactivate existing assignment
                existingManagerAssignment.setEnabled(true);
                existingManagerAssignment.setRelationshipType(relationshipType);
                manageUseRepository.save(existingManagerAssignment);
            } else {
                // Create new assignment
                ManageUser newManagerAssignment = new ManageUser();
                newManagerAssignment.setUser(user);
                newManagerAssignment.setManager(manager);
                newManagerAssignment.setEnabled(true);
                newManagerAssignment.setRelationshipType(relationshipType);
                manageUseRepository.save(newManagerAssignment);
            }
        }
        getUserWithManagersDtoById(userId);
    }



    public ManagerUserDto getUserWithManagersDtoById(Long userId) {
        User user = currentCompany.ownUser(userId);

        ManagerUserDto managerUserDto = new ManagerUserDto();
        managerUserDto.setUserId(user.getId());
        managerUserDto.setUserName(user.getName());
        managerUserDto.setLoginId(user.getLoginId());

        // Use FindLevelManager to build the complete hierarchical manager chain
        List<ManagerDto> managerDtos = findLevelManager.getAllManagers(user);
        managerUserDto.setManagers(managerDtos);

        return managerUserDto;
    }

    public List<ManagerUserDto> getUserWithManagersDto(List<String> loginId) throws Exception {
        List<User> userList = userRepository.findAllByLoginIdInAndOrganization_Id(loginId, currentCompany.id());

        if (userList.isEmpty()) {
            throw new NotFoundExceptionClass("User not found");
        }

        List<ManagerUserDto> result = new ArrayList<>();

        for (User user : userList) {
            ManagerUserDto dto = new ManagerUserDto(); // ✅ NEW DTO PER USER

            dto.setUserId(user.getId());
            dto.setUserName(user.getName());
            dto.setLoginId(user.getLoginId());

            List<ManagerDto> managerDtos = findLevelManager.getAllManagers(user);
            dto.setManagers(managerDtos);

            result.add(dto); // ✅ ADD TO LIST
        }

        return result;
    }

    public List<ManageUser> findAllUserManager() {
        List<ManageUser> manageUsers = manageUseRepository.findAllByUserOrganizationId(currentCompany.id());

        // For each manage user, check if any of their users has pending device requests
        for (ManageUser manageUser : manageUsers) {
            // Get the user ID from the manage user
            Long userId = manageUser.getUser().getId();

            // Check if this user has any pending device requests
            boolean hasPendingDeviceRequest = deviceRepository.existsByUserIdAndStatus(userId, DeviceStatus.PENDING);

            // Set the flag on the manage user
            manageUser.setHasDeviceRequest(hasPendingDeviceRequest);
        }

        return manageUsers;
    }

    public List<User> findAllManagers(){
        return manageUseRepository.findAllManagersByOrganization(currentCompany.id());
    }

    public ManageUserSummary getUserLogInWithManagersDto(){
        return getUserLogInWithManagersDto(null);
    }

    /** The signed-in user's approvers for a kind of request (LEAVE by default), following approval workflows. */
    public ManageUserSummary getUserLogInWithManagersDto(String requestType){
        User user= userService.getLoggedInUser();

        ManageUserSummary managerUserDto = new ManageUserSummary();
        managerUserDto.setUserId(user.getId());
        managerUserDto.setUserName(user.getName());
        managerUserDto.setLoginId(user.getLoginId());
        com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType type =
                com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType.LEAVE;
        if (requestType != null && !requestType.isBlank()) {
            type = com.kosign.bizweb_lms.org.service.ApprovalWorkflowService.requestType(requestType);
        }
        List<ManagerDto> managerDtos = findLevelManager.getApprovers(user, type);

        managerUserDto.setManagers(managerDtos);
        managerUserDto.setApproverRemark("This User are able to approve your request");
        // ✅ Only if user is NOT HR_ADMIN
        if (!user.getRoles().contains(Role.HR_ADMIN)) {
            try {
                // Department names repeat across companies: look only in the user's own company.
                String orgId = user.getOrganization() != null ? user.getOrganization().getId() : null;
                // The HR admin of the user's company, preferring one in a department named "HR"
                // (new companies only have a "General" department).
                User referrer = userRepository.findByOrganization_IdOrderByIdDesc(orgId).stream()
                        .filter(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                        .filter(u -> !"N".equals(u.getActiveStatus()))
                        .min(java.util.Comparator.comparing((User u) -> u.getDepartment() != null
                                        && "HR".equals(u.getDepartment().getName()) ? 0 : 1)
                                .thenComparing(User::getId))
                        .orElseThrow(() -> new NotFoundExceptionClass("Your company has no HR admin."));
                managerUserDto.setReferrerLoginId(referrer);
            } catch (Exception e) {
                throw new RuntimeException("Failed to retrieve HR user: " + e.getMessage(), e);
            }
        } else {
            // For HR_ADMIN users, set themselves as referrer
            managerUserDto.setReferrerLoginId(user);
        }
        managerUserDto.setReffererRemark("This User is able to see your request");

        return managerUserDto;
    }
}
