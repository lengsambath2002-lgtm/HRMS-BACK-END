package com.lsb.hrms.leave.service;

import com.lsb.hrms.leave.model.LeaveBalance;
import com.lsb.hrms.leave.model.LeaveType;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.leave.repository.LeaveBalanceRepository;
import com.lsb.hrms.leave.repository.LeaveRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.common.tenant.CompanySettings;
import com.lsb.hrms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/** Company-wide leave balances for HR (Leave operations), one column per leave type the company offers. */
@Service
@RequiredArgsConstructor
public class LeaveOpsService {

    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final CompanySettings companySettings;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveRepository leaveRepository;

    /**
     * Only the period part of {@link #balances(int)} ({year, started, validFrom, validUntil}), for the
     * policies page, without building everyone's balances. Same permission (leave.policy).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> period(int year) {
        roleService.requirePermission("leave.policy");
        List<LeaveBalance> all = leaveBalanceRepository.findByYearAndUser_Organization_Id(year, currentCompany.id());
        var period = all.stream().filter(b -> b.getValidUntil() != null).findFirst();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("year", year);
        m.put("started", !all.isEmpty());
        m.put("validFrom", period.map(b -> b.getValidFrom()).orElse(java.time.LocalDate.of(year, 1, 1)));
        m.put("validUntil", period.map(b -> b.getValidUntil()).orElse(java.time.LocalDate.of(year, 12, 31)));
        return m;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> balances(int year) {
        roleService.requirePermission("leave.policy");
        String orgId = currentCompany.id();
        List<LeaveType> types = companySettings.leaveTypesFor(orgId);

        Map<Long, List<LeaveBalance>> byUser = leaveBalanceRepository.findByYearAndUser_Organization_Id(year, orgId).stream()
                .collect(Collectors.groupingBy(b -> b.getUser().getId()));

        // days taken by everyone in one query (per person it was one query each)
        Map<Long, Map<String, Double>> takenByUser = new HashMap<>();
        for (Object[] r : leaveRepository.sumDayFractionByStatusAndOrgGroupByUserAndLeaveType(LeaveStatus.ACCEPTED, orgId, year)) {
            takenByUser.computeIfAbsent((Long) r[0], k -> new HashMap<>())
                    .put((String) r[1], r[2] == null ? 0.0 : ((Number) r[2]).doubleValue());
        }

        List<Map<String, Object>> people = currentCompany.ownUsers().stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .sorted(Comparator.comparing(u -> Optional.ofNullable(u.getFullName()).orElse(u.getLoginId())))
                .map(u -> person(u, types, byUser.getOrDefault(u.getId(), List.of()),
                        new HashMap<>(takenByUser.getOrDefault(u.getId(), Map.of()))))
                .toList();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("year", year);
        m.put("types", types.stream().map(t -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", t.getId());
            v.put("name", t.getName());
            return v;
        }).toList());
        m.put("people", people);
        m.put("started", !byUser.isEmpty());
        // the period the year's days can be used in (whole year unless HR generated a shorter one)
        var period = byUser.values().stream().flatMap(x -> x.stream()).filter(b -> b.getValidUntil() != null).findFirst();
        m.put("validFrom", period.map(b -> b.getValidFrom()).orElse(java.time.LocalDate.of(year, 1, 1)));
        m.put("validUntil", period.map(b -> b.getValidUntil()).orElse(java.time.LocalDate.of(year, 12, 31)));
        // once the year is started, active people with no balance yet (e.g. added afterwards in another way)
        m.put("missing", byUser.isEmpty() ? List.of() : people.stream()
                .filter(p -> ((Map<?, ?>) p.get("balances")).values().stream().allMatch(b -> ((Map<?, ?>) b).get("entitled") == null))
                .map(p -> p.get("name")).toList());
        return m;
    }

    private Map<String, Object> person(User u, List<LeaveType> types, List<LeaveBalance> own, Map<String, Double> taken) {
        Map<String, Double> entitled = new HashMap<>();
        own.forEach(b -> entitled.put(b.getLeaveType().getId(), b.getBalanceDay()));
        // Special leave is taken from annual leave first (same rule as the employee's own leave screen).
        double specialTaken = taken.getOrDefault("SPECIAL_LEAVE", 0.0);
        if (specialTaken > 0 && entitled.containsKey("ANNUAL_LEAVE")) {
            double alLeft = Math.max(0, entitled.get("ANNUAL_LEAVE") - taken.getOrDefault("ANNUAL_LEAVE", 0.0));
            double fromAl = Math.min(alLeft, specialTaken);
            taken.put("ANNUAL_LEAVE", taken.getOrDefault("ANNUAL_LEAVE", 0.0) + fromAl);
            taken.put("SPECIAL_LEAVE", specialTaken - fromAl);
        }

        Map<String, Object> balances = new LinkedHashMap<>();
        for (LeaveType t : types) {
            Double e = entitled.get(t.getId());
            double tk = taken.getOrDefault(t.getId(), 0.0);
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("entitled", e);
            b.put("taken", tk);
            b.put("available", e == null ? null : Math.max(0, e - tk));
            balances.put(t.getId(), b);
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", u.getId());
        p.put("name", Optional.ofNullable(u.getFullName()).orElse(u.getLoginId()));
        p.put("loginId", u.getLoginId());
        p.put("employeeNo", u.getInternalId());
        p.put("photo", u.getProfilePhoto());
        p.put("position", u.getPosition());
        p.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
        p.put("unitCode", u.getDepartment() == null ? null : u.getDepartment().getDepartmentCode());
        p.put("hiredDate", u.getHiredDate() == null ? null : u.getHiredDate().toString());
        p.put("balances", balances);
        return p;
    }
}
