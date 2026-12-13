package com.kosign.bizweb_lms.attendance.service;

import com.kosign.bizweb_lms.attendance.dto.AttendancePenaltyProjection;
import com.kosign.bizweb_lms.attendance.repository.AttendanceRepository;
import com.kosign.bizweb_lms.policy.service.CompanyRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.kosign.bizweb_lms.policy.service.CompanyRuleService.*;

/**
 * Days of annual leave counted for late arrivals and missed check-ins / check-outs, following the
 * company's attendance rules (Settings → Attendance policy):
 * <ul>
 *   <li>Off: nothing is counted.</li>
 *   <li>Warn (default): counted and shown to the employee, but the leave balance is not reduced.</li>
 *   <li>Deduct: counted and taken off the annual leave balance.</li>
 * </ul>
 * Only finished days from the hire date on count; holidays, weekends, approved leave and HR's attendance
 * exceptions never do.
 */
@Service
@RequiredArgsConstructor
public class AttendancePenaltyService {

    private final AttendanceRepository attendanceRepository;
    private final CompanyRuleService rules;

    /** {@link CompanyRuleService#PENALTY_OFF}, {@code PENALTY_WARN} or {@code PENALTY_DEDUCT}. */
    @Transactional(readOnly = true)
    public int mode(String orgId) {
        return (int) Math.round(rules.num(orgId, "attendance", "penaltyMode"));
    }

    /** One employee's counted days per year in the range (empty when the company has turned it off). */
    @Transactional(readOnly = true)
    public List<AttendancePenaltyProjection> forEmployee(String orgId, String loginId, LocalDate from, LocalDate to) {
        if (mode(orgId) == PENALTY_OFF) return List.of();
        return query(orgId, loginId, from, to);
    }

    /** Days to take off one employee's annual leave balance for the period: 0 unless the company deducts. */
    @Transactional(readOnly = true)
    public double deduction(String orgId, String loginId, LocalDate from, LocalDate to) {
        if (mode(orgId) != PENALTY_DEDUCT || loginId == null) return 0;
        return query(orgId, loginId, from, to).stream()
                .map(AttendancePenaltyProjection::getPenalty)
                .filter(p -> p != null)
                .mapToDouble(Double::doubleValue).sum();
    }

    /** Days to take off each employee's balance (by user id) for the period: empty unless the company deducts. */
    @Transactional(readOnly = true)
    public Map<Long, Double> deductionsByUser(String orgId, LocalDate from, LocalDate to) {
        Map<Long, Double> out = new HashMap<>();
        if (mode(orgId) != PENALTY_DEDUCT) return out;
        for (AttendancePenaltyProjection p : query(orgId, null, from, to)) {
            if (p.getUserId() != null && p.getPenalty() != null) out.merge(p.getUserId(), p.getPenalty(), Double::sum);
        }
        return out;
    }

    private List<AttendancePenaltyProjection> query(String orgId, String loginId, LocalDate from, LocalDate to) {
        return attendanceRepository.getAttendancesByDate(from, to, orgId, loginId,
                (int) Math.round(rule(orgId, "lateGraceMinutes")),
                rule(orgId, "lateMinorCount"), rule(orgId, "lateMinorDays"),
                rule(orgId, "lateMidCount"), rule(orgId, "lateMidDays"),
                rule(orgId, "lateMajorDays"),
                rule(orgId, "missInDays"), rule(orgId, "missOutDays"), rule(orgId, "missBothDays"));
    }

    private double rule(String orgId, String key) {
        return rules.num(orgId, "attendance", key);
    }
}
