package com.lsb.hrms.policy.service;

import com.lsb.hrms.checkin.service.CheckInService;
import com.lsb.hrms.common.security.ApiAccess;
import com.lsb.hrms.common.tenant.CompanySettings;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.leave.service.LeaveOpsService;
import com.lsb.hrms.overtime.service.JobTypeService;
import com.lsb.hrms.schedule.service.WorkScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.lsb.hrms.common.response.Parts.part;

/**
 * The company settings the policies page quotes (GET /v1/rules?include=context). Each lookup calls the
 * same service as its own endpoint and keeps its permission; one the caller may not read is null.
 */
@Service
@RequiredArgsConstructor
public class PolicyContextService {

    private final RoleService roleService;
    private final CompanySettings companySettings;
    private final LeaveOpsService leaveOpsService;
    private final JobTypeService jobTypeService;
    private final WorkScheduleService workScheduleService;
    private final CheckInService checkInService;
    private final ApiAccess apiAccess;

    public Map<String, Object> context() {
        Map<String, Object> m = new LinkedHashMap<>();
        // GET /admin/leave-types: the request filter's rule for that path (HR admins only) plus its leave.policy check
        m.put("leaveTypes", part("leaveTypes", () -> {
            if (!apiAccess.allows("/admin/leave-types", "GET")) return null;
            return companySettings.leaveSettings(roleService.requirePermission("leave.policy").getOrganization().getId());
        }));
        // {year, started, validFrom, validUntil} of GET /v1/leave-ops/balances?year=<this year> (leave.policy)
        m.put("leavePeriod", part("leavePeriod", () -> leaveOpsService.period(LocalDate.now().getYear())));
        // GET /v1/job-types (overtime.policy)
        m.put("jobTypes", part("jobTypes", jobTypeService::list));
        // GET /v1/schedules (attendance.policy)
        m.put("schedules", part("schedules", workScheduleService::overview));
        // GET /v1/checkin/setup (attendance.policy)
        m.put("checkIn", part("checkIn", checkInService::overview));
        return m;
    }
}
