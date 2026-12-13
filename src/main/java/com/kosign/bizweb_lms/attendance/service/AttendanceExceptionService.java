package com.kosign.bizweb_lms.attendance.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.attendance.model.AttException;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.attendance.repository.AttExceptionRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Attendance exceptions: date ranges when a person is excused from attendance checks (training, field work,
 * business trip). Days inside one are never counted as late, early, or missed check-in/out.
 */
@Service
@RequiredArgsConstructor
public class AttendanceExceptionService {

    private static final String PERM = "attendance.policy";
    private final AttExceptionRepository exceptions;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        roleService.requirePermission(PERM);
        return exceptions.findByUser_Organization_IdOrderByStartDateDescIdDesc(currentCompany.id()).stream().map(this::row).toList();
    }

    /** Adds the same exception for each person: { userIds, startDate, endDate, reason }. */
    @Transactional
    public List<Map<String, Object>> create(Map<String, Object> body) {
        roleService.requirePermission(PERM);
        Range r = range(body);
        List<User> people = people(body.get("userIds"));
        List<String> clash = new ArrayList<>();
        for (User u : people) {
            if (overlaps(u, r, null)) clash.add(name(u));
        }
        if (!clash.isEmpty()) {
            throw bad((clash.size() == 1 ? clash.get(0) + " already has" : String.join(", ", clash.subList(0, Math.min(3, clash.size())))
                    + (clash.size() > 3 ? " and " + (clash.size() - 3) + " more" : "") + " already have")
                    + " an exception on some of these days.");
        }
        List<Map<String, Object>> made = new ArrayList<>();
        for (User u : people) {
            AttException e = new AttException();
            e.setUser(u);
            e.setStartDate(r.start);
            e.setEndDate(r.end);
            e.setReason(r.reason);
            made.add(row(exceptions.save(e)));
        }
        return made;
    }

    @Transactional
    public Map<String, Object> update(long id, Map<String, Object> body) {
        roleService.requirePermission(PERM);
        AttException e = own(id);
        Range r = range(body);
        if (overlaps(e.getUser(), r, id)) throw bad(name(e.getUser()) + " already has an exception on some of these days.");
        e.setStartDate(r.start);
        e.setEndDate(r.end);
        e.setReason(r.reason);
        return row(exceptions.save(e));
    }

    @Transactional
    public void delete(long id) {
        roleService.requirePermission(PERM);
        exceptions.delete(own(id));
    }

    private AttException own(long id) {
        AttException e = exceptions.findById(id).orElse(null);
        if (e == null || !currentCompany.owns(e.getUser())) throw new AuthException(HttpStatus.NOT_FOUND, "Exception not found.");
        return e;
    }

    /** The attendance reports read one exception per person per day, so ranges of one person must not overlap. */
    private boolean overlaps(User u, Range r, Long except) {
        return exceptions.findByUser(u).stream().anyMatch(x -> !Objects.equals(x.getId(), except)
                && !x.getStartDate().isAfter(r.end) && !x.getEndDate().isBefore(r.start));
    }

    private List<User> people(Object raw) {
        if (!(raw instanceof Collection<?> c) || c.isEmpty()) throw bad("Choose at least one person.");
        if (c.size() > 5000) throw bad("Too many people at once.");
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Object o : c) {
            try {
                ids.add(Long.valueOf(String.valueOf(o)));
            } catch (NumberFormatException ex) {
                throw bad("Unknown person: " + o);
            }
        }
        return ids.stream().map(currentCompany::ownUser).toList();
    }

    private record Range(LocalDate start, LocalDate end, String reason) {}

    private static Range range(Map<String, Object> body) {
        LocalDate start, end;
        try {
            start = LocalDate.parse(String.valueOf(body.get("startDate")));
            end = body.get("endDate") == null || String.valueOf(body.get("endDate")).isBlank() ? start : LocalDate.parse(String.valueOf(body.get("endDate")));
        } catch (Exception ex) {
            throw bad("Give a start and end date (YYYY-MM-DD).");
        }
        if (end.isBefore(start)) throw bad("The end date is before the start date.");
        if (ChronoUnit.DAYS.between(start, end) > 366) throw bad("An exception can last at most a year.");
        String reason = body.get("reason") == null ? "" : body.get("reason").toString().trim();
        if (reason.isEmpty()) throw bad("Give a reason.");
        if (reason.length() > 255) throw bad("Keep the reason under 255 characters.");
        return new Range(start, end, reason);
    }

    private Map<String, Object> row(AttException e) {
        User u = e.getUser();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("startDate", e.getStartDate());
        m.put("endDate", e.getEndDate());
        m.put("days", ChronoUnit.DAYS.between(e.getStartDate(), e.getEndDate()) + 1);
        m.put("reason", e.getReason());
        m.put("userId", u.getId());
        m.put("name", name(u));
        m.put("loginId", u.getLoginId());
        m.put("photo", u.getProfilePhoto());
        m.put("position", u.getPosition());
        m.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
        m.put("unitCode", u.getDepartment() == null ? null : u.getDepartment().getDepartmentCode());
        return m;
    }

    private static String name(User u) {
        return Optional.ofNullable(u.getFullName()).filter(s -> !s.isBlank()).orElse(u.getLoginId());
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
