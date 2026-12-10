package com.kosign.bizweb_lms.utils;

import com.kosign.bizweb_lms.dto.ManagerDto;
import com.kosign.bizweb_lms.model.ManageUser;
import com.kosign.bizweb_lms.model.User;
import com.kosign.bizweb_lms.repository.ManageUseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class FindLevelManager {
    private final ManageUseRepository manageUseRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.service.org.ApprovalWorkflowService> workflows;

    /**
     * Approvers of a request of this kind (LEAVE, OVERTIME...): the company's approval workflow for
     * the employee's unit when one exists, otherwise the employee's assigned managers.
     */
    public List<ManagerDto> getApprovers(User user, com.kosign.bizweb_lms.model.org.ApprovalWorkflow.RequestType type) {
        com.kosign.bizweb_lms.service.org.ApprovalWorkflowService service = workflows.getIfAvailable();
        if (service != null && type != null) {
            List<ManagerDto> fromWorkflow = service.resolve(user, type, java.time.LocalDate.now());
            if (!fromWorkflow.isEmpty()) return fromWorkflow;
        }
        return getAllManagers(user);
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
