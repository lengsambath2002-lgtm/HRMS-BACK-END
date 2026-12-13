package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class FindLevelManager {
    private final ManageUseRepository manageUseRepository;
    private final com.kosign.bizweb_lms.employee.repository.UserRepository userRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.org.service.ApprovalWorkflowService> workflows;

    /**
     * Approvers of a request of this kind (LEAVE, OVERTIME...): the company's approval workflow for
     * the employee's unit when one exists, otherwise the employee's assigned managers.
     */
    public List<ManagerDto> getApprovers(User user, com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType type) {
        com.kosign.bizweb_lms.org.service.ApprovalWorkflowService service = workflows.getIfAvailable();
        if (service != null && type != null) {
            List<ManagerDto> fromWorkflow = service.resolve(user, type, java.time.LocalDate.now());
            if (!fromWorkflow.isEmpty()) return fromWorkflow;
        }
        List<ManagerDto> managers = getAllManagers(user);
        return managers.isEmpty() ? fallbackApprovers(user) : managers;
    }

    /**
     * Nobody above this person (no workflow, no manager): the company's other active HR admins approve. The only HR
     * admin of a company approves their own requests, so the top of the company can still take leave.
     */
    private List<ManagerDto> fallbackApprovers(User user) {
        if (user.getOrganization() == null) return List.of();
        List<User> admins = userRepository.findByOrganization_IdOrderByIdDesc(user.getOrganization().getId()).stream()
                .filter(u -> "Y".equalsIgnoreCase(u.getActiveStatus() == null ? "Y" : u.getActiveStatus()))
                .filter(u -> u.getRoles() != null && u.getRoles().contains(com.kosign.bizweb_lms.employee.model.Role.HR_ADMIN))
                .sorted(Comparator.comparing(User::getId))
                .toList();
        List<User> others = admins.stream().filter(u -> !u.getId().equals(user.getId())).toList();
        List<User> chosen = !others.isEmpty() ? others.subList(0, 1)
                : admins.stream().anyMatch(u -> u.getId().equals(user.getId())) ? List.of(user) : List.of();
        List<ManagerDto> out = new ArrayList<>();
        for (User a : chosen) {
            String name = a.getFullName() == null || a.getFullName().isBlank() ? a.getLoginId() : a.getFullName();
            out.add(new ManagerDto(a.getId(), name, a.getLoginId(), 1, a.getId().equals(user.getId()) ? "self-top-admin" : "hr-admin"));
        }
        return out;
    }

    public List<ManagerDto> getAllManagers(User user) {

        List<Object[]> rows = manageUseRepository.findManagersByUser(user.getId());

        List<ManagerDto> result = new ArrayList<>();

        for (Object[] r : rows) {
            Integer level = (Integer) r[4];

            result.add(new ManagerDto(
                    ((Number) r[1]).longValue(),
                    (String) r[2],
                    (String) r[3],
                    level,
                    "manager-level-" + level
            ));
        }

        return result;
    }

    private void traverse(
            Long userId,
            int level,
            Map<Long, List<Object[]>> map,
            Set<Long> visited,
            List<ManagerDto> result
    ) {
        if (!map.containsKey(userId)) return;

        for (Object[] r : map.get(userId)) {
            Long managerId = ((Number) r[1]).longValue();

            if (visited.contains(managerId)) continue;

            visited.add(managerId);

            ManagerDto dto = new ManagerDto(
                    managerId,
                    (String) r[2],
                    (String) r[3],
                    level,
                    "manager-level-" + level
            );

            result.add(dto);

            traverse(managerId, level, map, visited, result);
        }
    }
}
