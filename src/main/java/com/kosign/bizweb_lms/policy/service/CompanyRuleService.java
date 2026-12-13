package com.kosign.bizweb_lms.policy.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.policy.model.CompanyRule;
import com.kosign.bizweb_lms.policy.repository.CompanyRuleRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * The leave, overtime and attendance rules a company can change. Each rule has a default (what the app always
 * did) and limits; Cambodian Labour Law caps (10 working hours a day) are fixed and not editable.
 */
@Service
@RequiredArgsConstructor
public class CompanyRuleService {

    /** A number rule: area, default, min, max. Text rules (notes) have no limits. */
    public record Rule(String area, String key, double def, double min, double max) {}

    /** attendance.penaltyMode: late / missed check-ins are not counted, only shown, or taken off annual leave */
    public static final int PENALTY_OFF = 0;
    public static final int PENALTY_WARN = 1;
    public static final int PENALTY_DEDUCT = 2;

    public static final List<Rule> RULES = List.of(
            new Rule("leave", "sickMinDays", 3, 0, 30),
            new Rule("leave", "specialMaxDays", 6, 0, 60),
            // days an employee may request beyond their balance (borrowed from leave still to be earned)
            new Rule("leave", "advanceDays", 0, 0, 30),
            new Rule("overtime", "minHours", 1, 0.5, 4),
            new Rule("overtime", "weekdayNormalMaxHours", 2, 0, 2),
            new Rule("overtime", "weekdayExceptionalMaxHours", 3, 0, 3),
            new Rule("attendance", "duplicateSeconds", 60, 10, 600),
            new Rule("attendance", "gpsAllowanceMeters", 50, 0, 200),
            // reminders: minutes after the start / end of the working day; 0 turns the reminder off
            new Rule("attendance", "remindCheckInMinutes", 10, 0, 120),
            new Rule("attendance", "remindCheckOutMinutes", 15, 0, 120),
            // Late arrivals and missed check-ins/outs: 0 = not counted, 1 = shown as a warning (default),
            // 2 = deducted from annual leave. Cambodian Labour Law (Art. 166) grants 1.5 days of paid annual
            // leave per month of service, so deducting it is the company's choice, never the default.
            new Rule("attendance", "penaltyMode", PENALTY_WARN, PENALTY_OFF, PENALTY_DEDUCT),
            new Rule("attendance", "lateGraceMinutes", 1, 0, 30),
            // late by less than 15 minutes: every N times in a month cost D days
            new Rule("attendance", "lateMinorCount", 4, 1, 31),
            new Rule("attendance", "lateMinorDays", 0.25, 0, 1),
            // late by 15 to 60 minutes: every N times in a month cost D days
            new Rule("attendance", "lateMidCount", 2, 1, 31),
            new Rule("attendance", "lateMidDays", 0.5, 0, 1),
            // late by more than an hour, or a missed check-in / check-out / both: days each time
            new Rule("attendance", "lateMajorDays", 0.5, 0, 1),
            new Rule("attendance", "missInDays", 0.5, 0, 1),
            new Rule("attendance", "missOutDays", 0.5, 0, 1),
            new Rule("attendance", "missBothDays", 1, 0, 1));

    /** Rules that only take whole numbers. */
    private static final Set<String> WHOLE = Set.of("penaltyMode", "lateGraceMinutes", "lateMinorCount", "lateMidCount");
    public static final List<String> AREAS = List.of("leave", "overtime", "attendance");
    private static final Map<String, String> PERMISSION = Map.of(
            "leave", "leave.policy", "overtime", "overtime.policy", "attendance", "attendance.policy");

    private final CompanyRuleRepository repository;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    /** A number rule's value for a company (its own value, else the default). */
    @Transactional(readOnly = true)
    public double num(String orgId, String area, String key) {
        Rule r = rule(area, key);
        if (orgId == null) return r.def();
        return repository.findByOrgIdAndKey(orgId, area + "." + key)
                .map(CompanyRule::getValue).map(v -> {
                    try {
                        return Double.parseDouble(v);
                    } catch (Exception e) {
                        return r.def();
                    }
                }).orElse(r.def());
    }

    /** All rules of the signed-in user's company, by area: { leave: { sickMinDays: 3, ..., notes, updatedAt, updatedBy } }. */
    @Transactional(readOnly = true)
    public Map<String, Object> all() {
        String orgId = currentCompany.id();
        Map<String, String> own = new HashMap<>();
        repository.findByOrgId(orgId).forEach(r -> own.put(r.getKey(), r.getValue()));
        Map<String, Object> out = new LinkedHashMap<>();
        for (String area : AREAS) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (Rule r : RULES) {
                if (!r.area().equals(area)) continue;
                String v = own.get(area + "." + r.key());
                double val;
                try {
                    val = v == null ? r.def() : Double.parseDouble(v);
                } catch (Exception e) {
                    val = r.def();
                }
                m.put(r.key(), val);
            }
            m.put("notes", own.getOrDefault(area + ".notes", ""));
            m.put("updatedAt", own.get(area + ".updatedAt"));
            m.put("updatedBy", own.get(area + ".updatedBy"));
            out.put(area, m);
        }
        Map<String, Object> limits = new LinkedHashMap<>();
        RULES.forEach(r -> limits.put(r.area() + "." + r.key(), Map.of("default", r.def(), "min", r.min(), "max", r.max())));
        out.put("limits", limits);
        Map<String, Boolean> can = new LinkedHashMap<>();
        AREAS.forEach(a -> can.put(a, roleService.has(PERMISSION.get(a))));
        out.put("canManage", can);
        return out;
    }

    /** Save one area's rules: number values within their limits, plus free-text notes (Markdown). */
    @Transactional
    public Map<String, Object> save(String area, Map<String, Object> body) {
        if (!AREAS.contains(area)) throw new AuthException(HttpStatus.NOT_FOUND, "Unknown policy.");
        var me = roleService.requirePermission(PERMISSION.get(area));
        String orgId = currentCompany.id();
        for (Rule r : RULES) {
            if (!r.area().equals(area) || !body.containsKey(r.key())) continue;
            double v;
            try {
                v = Double.parseDouble(String.valueOf(body.get(r.key())));
            } catch (Exception e) {
                throw bad("Enter a number for every rule.");
            }
            if (WHOLE.contains(r.key()) && v != Math.rint(v))
                throw bad(label(r.key()) + " must be a whole number.");
            if (v < r.min() || v > r.max())
                throw bad(String.format("%s must be between %s and %s.", label(r.key()), trim(r.min()), trim(r.max())));
            put(orgId, area + "." + r.key(), trim(v));
        }
        if ("overtime".equals(area) && num(orgId, area, "weekdayExceptionalMaxHours") < num(orgId, area, "weekdayNormalMaxHours"))
            throw bad("The urgent-work maximum cannot be lower than the normal maximum.");
        if (body.containsKey("notes")) {
            String notes = Objects.toString(body.get("notes"), "");
            if (notes.length() > 50_000) throw bad("The notes are too long.");
            put(orgId, area + ".notes", notes);
        }
        put(orgId, area + ".updatedAt", LocalDateTime.now().withNano(0).toString());
        put(orgId, area + ".updatedBy", Optional.ofNullable(me.getFullName()).filter(s -> !s.isBlank()).orElse(me.getLoginId()));
        return all();
    }

    private void put(String orgId, String key, String value) {
        CompanyRule r = repository.findByOrgIdAndKey(orgId, key).orElseGet(() -> {
            CompanyRule n = new CompanyRule();
            n.setOrgId(orgId);
            n.setKey(key);
            return n;
        });
        r.setValue(value);
        repository.save(r);
    }

    private static Rule rule(String area, String key) {
        return RULES.stream().filter(r -> r.area().equals(area) && r.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown rule " + area + "." + key));
    }

    private static String label(String key) {
        return switch (key) {
            case "sickMinDays" -> "Minimum sick leave";
            case "specialMaxDays" -> "Maximum special leave";
            case "minHours" -> "Minimum overtime";
            case "weekdayNormalMaxHours" -> "Normal weekday overtime";
            case "weekdayExceptionalMaxHours" -> "Urgent weekday overtime";
            case "duplicateSeconds" -> "Repeat punch window";
            case "gpsAllowanceMeters" -> "GPS allowance";
            case "remindCheckInMinutes" -> "Check-in reminder";
            case "remindCheckOutMinutes" -> "Check-out reminder";
            case "advanceDays" -> "Days in advance";
            case "penaltyMode" -> "Late and missed check-ins";
            case "lateGraceMinutes" -> "Grace period";
            case "lateMinorCount" -> "Short lates per deduction";
            case "lateMinorDays" -> "Days per short-late deduction";
            case "lateMidCount" -> "Lates (15–60 min) per deduction";
            case "lateMidDays" -> "Days per late (15–60 min) deduction";
            case "lateMajorDays" -> "Days per late over 1 hour";
            case "missInDays" -> "Days per missed check-in";
            case "missOutDays" -> "Days per missed check-out";
            case "missBothDays" -> "Days per day with no check-in or out";
            default -> key;
        };
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
