package com.kosign.bizweb_lms.common.tenant;

import com.kosign.bizweb_lms.leave.model.CompanyLeaveType;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.schedule.model.WorkHourSet;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import com.kosign.bizweb_lms.leave.repository.CompanyLeaveTypeRepository;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import com.kosign.bizweb_lms.schedule.repository.WorkHourSetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Per-company settings that other services read for a given company (by organization id):
 * which leave types the company offers with how many days, and the company's default work hours.
 * It takes the company as a parameter, so it also works outside a signed-in request.
 */
@Service
@RequiredArgsConstructor
public class CompanySettings {

    public static final String DEFAULT_START = "08:00";
    public static final String DEFAULT_END = "17:00";

    private final LeaveTypeRepository leaveTypeRepository;
    private final CompanyLeaveTypeRepository companyLeaveTypeRepository;
    private final HourSetRepository hourSetRepository;
    private final WorkHourSetRepository workHourSetRepository;
    private final com.kosign.bizweb_lms.org.repository.OrganizationRepository organizationRepository;

    /** The company id of a user, or null when the user has no company. */
    public static String orgOf(com.kosign.bizweb_lms.employee.model.User user) {
        return user == null || user.getOrganization() == null ? null : user.getOrganization().getId();
    }

    /** The leave types a company offers (all types unless the company turned some off). */
    @Transactional(readOnly = true)
    public List<LeaveType> leaveTypesFor(String orgId) {
        Map<String, CompanyLeaveType> own = ownLeaveSettings(orgId);
        return leaveTypeRepository.findAll().stream()
                .filter(t -> visible(t, orgId))
                .filter(t -> !own.containsKey(t.getId()) || own.get(t.getId()).isEnabled())
                .sorted(Comparator.comparing((LeaveType t) -> t.getOrgId() != null).thenComparing(LeaveType::getName))
                .toList();
    }

    /** Days a year a new employee of the company gets for this leave type. */
    @Transactional(readOnly = true)
    public double defaultDays(String orgId, LeaveType type) {
        return companyLeaveTypeRepository.findByOrgIdAndLeaveTypeId(orgId, type.getId())
                .map(CompanyLeaveType::getDefaultBalanceDay)
                .orElse(type.getDefaultBalanceDay() == null ? 0.0 : type.getDefaultBalanceDay());
    }

    /** Copies of the company's leave types showing the company's own days; safe to return (never saved). */
    @Transactional(readOnly = true)
    public List<LeaveType> leaveTypesWithCompanyDays(String orgId) {
        Map<String, CompanyLeaveType> own = ownLeaveSettings(orgId);
        return leaveTypesFor(orgId).stream()
                .map(t -> new LeaveType(t.getId(), t.getName(),
                        own.containsKey(t.getId()) ? own.get(t.getId()).getDefaultBalanceDay() : t.getDefaultBalanceDay(),
                        t.getDescription()))
                .toList();
    }

    /** Every leave type with the company's setting (for the settings screen). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> leaveSettings(String orgId) {
        Map<String, CompanyLeaveType> own = ownLeaveSettings(orgId);
        return leaveTypeRepository.findAll().stream()
                .filter(t -> visible(t, orgId))
                .sorted(Comparator.comparing((LeaveType t) -> t.getOrgId() != null).thenComparing(LeaveType::getName))
                .map(t -> {
                    CompanyLeaveType c = own.get(t.getId());
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", t.getId());
                    row.put("name", t.getName());
                    row.put("description", t.getDescription());
                    row.put("standardDays", t.getDefaultBalanceDay());
                    row.put("defaultBalanceDay", c != null ? c.getDefaultBalanceDay() : t.getDefaultBalanceDay());
                    row.put("enabled", c == null || c.isEnabled());
                    row.put("custom", t.getOrgId() != null);
                    return row;
                })
                .toList();
    }

    @Transactional
    public void saveLeaveSetting(String orgId, String leaveTypeId, Double days, Boolean enabled) {
        LeaveType type = leaveTypeRepository.findById(leaveTypeId)
                .filter(t -> visible(t, orgId))
                .orElseThrow(() -> new IllegalArgumentException("Unknown leave type: " + leaveTypeId));
        if (days != null && (days < 0 || days > 366)) {
            throw new IllegalArgumentException("Days must be between 0 and 366.");
        }
        CompanyLeaveType row = companyLeaveTypeRepository.findByOrgIdAndLeaveTypeId(orgId, leaveTypeId)
                .orElseGet(() -> {
                    CompanyLeaveType c = new CompanyLeaveType();
                    c.setOrgId(orgId);
                    c.setLeaveTypeId(leaveTypeId);
                    c.setDefaultBalanceDay(type.getDefaultBalanceDay() == null ? 0.0 : type.getDefaultBalanceDay());
                    return c;
                });
        if (days != null) row.setDefaultBalanceDay(days);
        if (enabled != null) row.setEnabled(enabled);
        companyLeaveTypeRepository.save(row);
    }

    /**
     * The company's default work hours: the schedule chosen in company settings, else its first hour
     * set. A company without any gets a full-time 08:00-17:00 schedule created.
     */
    @Transactional
    public HourSet defaultHourSet(String orgId) {
        if (orgId == null) throw new IllegalArgumentException("The employee has no company.");
        HourSet chosen = organizationRepository.findById(orgId)
                .map(com.kosign.bizweb_lms.org.model.Organization::getDefaultHourSetId)
                .flatMap(id -> hourSetRepository.findByIdAndOrgId(id, orgId))
                .orElse(null);
        if (chosen != null) return chosen;
        List<HourSet> own = hourSetRepository.findByOrgIdOrderByIdAsc(orgId);
        if (!own.isEmpty()) return own.get(0);
        return createDefaultSchedule(orgId);
    }

    /** The company's hour set with this id, or null. */
    @Transactional(readOnly = true)
    public HourSet ownHourSet(String orgId, Long hourSetId) {
        return hourSetId == null ? null : hourSetRepository.findByIdAndOrgId(hourSetId, orgId).orElse(null);
    }

    @Transactional
    public HourSet createDefaultSchedule(String orgId) {
        WorkHourSet schedule = workHourSetRepository.findFirstByOrgIdAndWorkTypeOrderByIdAsc(orgId, WorkType.FULL_TIME)
                .orElseGet(() -> {
                    WorkHourSet w = new WorkHourSet();
                    w.setWorkType(WorkType.FULL_TIME);
                    w.setOrgId(orgId);
                    return workHourSetRepository.save(w);
                });
        HourSet hours = new HourSet();
        hours.setStartWorkTime(DEFAULT_START);
        hours.setEndWorkTime(DEFAULT_END);
        hours.setOrgId(orgId);
        hours.setWorkHourSet(schedule);
        return hourSetRepository.save(hours);
    }

    /** A company sees the standard types and the ones it added; never another company's. */
    private static boolean visible(LeaveType t, String orgId) {
        return t.getOrgId() == null || t.getOrgId().equals(orgId);
    }

    /** Add a leave type of the company's own (e.g. "Study leave"). */
    @Transactional
    public void createLeaveType(String orgId, String name, String description, Double days) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Give the leave type a name.");
        if (name.length() > 80) throw new IllegalArgumentException("The name is too long.");
        if (days == null || days < 0 || days > 366) throw new IllegalArgumentException("Days must be between 0 and 366.");
        String finalName = name;
        if (leaveTypeRepository.findAll().stream().anyMatch(t -> visible(t, orgId) && t.getName().equalsIgnoreCase(finalName)))
            throw new IllegalArgumentException("There is already a leave type called " + name + ".");
        LeaveType t = new LeaveType("C_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(),
                name, days, description == null ? "" : description.trim());
        t.setOrgId(orgId);
        leaveTypeRepository.save(t);
    }

    /** Rename / describe a type the company added. Standard types keep their names. */
    @Transactional
    public void updateLeaveTypeDetails(String orgId, String leaveTypeId, String name, String description) {
        if (name == null && description == null) return;
        LeaveType t = leaveTypeRepository.findById(leaveTypeId).filter(x -> visible(x, orgId))
                .orElseThrow(() -> new IllegalArgumentException("Unknown leave type: " + leaveTypeId));
        if (t.getOrgId() == null) throw new IllegalArgumentException("Standard leave types cannot be renamed. Switch it off and add your own instead.");
        if (name != null) {
            String n = name.trim();
            if (n.isEmpty() || n.length() > 80) throw new IllegalArgumentException("Give the leave type a name (up to 80 characters).");
            if (leaveTypeRepository.findAll().stream().anyMatch(x -> visible(x, orgId) && !x.getId().equals(leaveTypeId) && x.getName().equalsIgnoreCase(n)))
                throw new IllegalArgumentException("There is already a leave type called " + n + ".");
            t.setName(n);
        }
        if (description != null) t.setDescription(description.trim());
        leaveTypeRepository.save(t);
    }

    /** Delete a type the company added, as long as no balance or request uses it. */
    @Transactional
    public void deleteLeaveType(String orgId, String leaveTypeId, long uses) {
        LeaveType t = leaveTypeRepository.findById(leaveTypeId).filter(x -> visible(x, orgId))
                .orElseThrow(() -> new IllegalArgumentException("Unknown leave type: " + leaveTypeId));
        if (t.getOrgId() == null) throw new IllegalArgumentException("Standard leave types cannot be deleted. Switch it off instead.");
        if (uses > 0) throw new IllegalArgumentException(t.getName() + " is used by " + uses + " balance or leave records. Switch it off instead.");
        companyLeaveTypeRepository.findByOrgIdAndLeaveTypeId(orgId, leaveTypeId).ifPresent(companyLeaveTypeRepository::delete);
        leaveTypeRepository.delete(t);
    }

    private Map<String, CompanyLeaveType> ownLeaveSettings(String orgId) {
        return companyLeaveTypeRepository.findByOrgId(orgId).stream()
                .collect(Collectors.toMap(CompanyLeaveType::getLeaveTypeId, Function.identity(), (a, b) -> a));
    }
}
