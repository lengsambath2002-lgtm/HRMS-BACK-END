package com.kosign.bizweb_lms.calendar.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.calendar.model.CalendarEvent;
import com.kosign.bizweb_lms.calendar.repository.CalendarEventRepository;
import com.kosign.bizweb_lms.org.service.OrgSupport;
import com.kosign.bizweb_lms.org.service.OrgTreeRules;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The company calendar: meetings anyone can organise, and company events / holidays that people with
 * the "holidays.manage" permission (and HR) manage. Everyone only ever sees their own company's events,
 * and of those only the ones they are invited to (directly, through their unit, or company-wide).
 */
@Service
@RequiredArgsConstructor
public class CalendarService {

    public static final String PERM_CALENDAR = "holidays.manage";
    private static final int MAX_RANGE_DAYS = 400;

    private final CalendarEventRepository repository;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final OrgSupport org;

    // ------------------------------------------------------------------ read

    /** Events overlapping [from, to) that the signed-in user may see. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String from, String to) {
        LocalDate start = parseDay(from, "from");
        LocalDate end = parseDay(to, "to");
        if (!end.isAfter(start)) throw bad("\"to\" must be after \"from\".");
        if (start.plusDays(MAX_RANGE_DAYS).isBefore(end)) throw bad("Ask for at most " + MAX_RANGE_DAYS + " days at a time.");

        User me = currentCompany.user();
        String orgId = currentCompany.id();
        boolean manager = canManage();
        Set<Long> myUnits = myUnitAndAncestors(me, orgId);
        Lookup lookup = new Lookup(orgId);
        return repository.overlapping(orgId, start.atStartOfDay(), end.atStartOfDay()).stream()
                .filter(e -> manager || sees(e, me, myUnits))
                .map(e -> view(e, me, manager, lookup))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long id) {
        User me = currentCompany.user();
        String orgId = currentCompany.id();
        CalendarEvent e = own(id);
        boolean manager = canManage();
        if (!manager && !sees(e, me, myUnitAndAncestors(me, orgId))) throw notFound();
        return view(e, me, manager, new Lookup(orgId));
    }

    /** People and units of the company, for choosing who to invite. */
    @Transactional(readOnly = true)
    public Map<String, Object> directory() {
        String orgId = currentCompany.id();
        List<Map<String, Object>> people = currentCompany.ownUsers().stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .sorted(Comparator.comparing(u -> nvl(u.getFullName(), nvl(u.getName(), ""))))
                .map(u -> {
                    Map<String, Object> p = new LinkedHashMap<>();
                    p.put("id", u.getId());
                    p.put("name", displayName(u));
                    p.put("photo", u.getProfilePhoto());
                    p.put("position", u.getPosition());
                    p.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
                    return p;
                })
                .toList();
        List<Map<String, Object>> units = org.units(orgId).stream()
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("name", d.getName());
                    m.put("type", d.getUnitTypeOrDefault().name());
                    m.put("parentId", d.getParentId());
                    return m;
                })
                .toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("people", people);
        m.put("units", units);
        m.put("canManage", canManage());
        return m;
    }

    // ------------------------------------------------------------------ write

    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        User me = currentCompany.user();
        CalendarEvent e = new CalendarEvent();
        e.setOrgId(currentCompany.id());
        e.setOrganizerId(me.getId());
        apply(e, body, true);
        repository.save(e);
        return view(e, me, canManage(), new Lookup(e.getOrgId()));
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> body) {
        User me = currentCompany.user();
        CalendarEvent e = own(id);
        requireCanEdit(e, me);
        apply(e, body, false);
        repository.save(e);
        return view(e, me, canManage(), new Lookup(e.getOrgId()));
    }

    @Transactional
    public void delete(Long id) {
        User me = currentCompany.user();
        CalendarEvent e = own(id);
        requireCanEdit(e, me);
        repository.delete(e);
    }

    // ------------------------------------------------------------------ rules

    private void apply(CalendarEvent e, Map<String, Object> body, boolean creating) {
        boolean manager = canManage();

        CalendarEvent.Type type = e.getType();
        if (creating || body.containsKey("type")) {
            try {
                type = CalendarEvent.Type.valueOf(str(body.get("type"), "MEETING").toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw bad("Type must be MEETING, EVENT or HOLIDAY.");
            }
        }
        if (type != CalendarEvent.Type.MEETING && !manager) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR can add company events and holidays.");
        }
        e.setType(type);

        if (creating || body.containsKey("title")) {
            String title = str(body.get("title"), "").trim();
            if (title.isEmpty()) throw bad("Give it a title.");
            if (title.length() > 150) throw bad("The title is too long (150 characters at most).");
            e.setTitle(title);
        }
        if (body.containsKey("description")) e.setDescription(limit(str(body.get("description"), null), 2000, "description"));
        if (body.containsKey("location")) e.setLocation(limit(str(body.get("location"), null), 200, "location"));
        if (body.containsKey("meetingLink")) {
            String link = limit(str(body.get("meetingLink"), null), 500, "meeting link");
            if (link != null && !link.matches("(?i)^https?://\\S+$")) throw bad("The meeting link must start with http:// or https://.");
            e.setMeetingLink(link);
        }

        // time. All-day: "start" and "end" are the first and last day (yyyy-MM-dd), and the stored end is
        // the start of the day after the last day. Otherwise both are date-times.
        boolean allDay = body.containsKey("allDay") ? truthy(body.get("allDay")) : e.isAllDay();
        if (type == CalendarEvent.Type.HOLIDAY) allDay = true;
        if (creating || body.containsKey("start") || body.containsKey("end") || allDay != e.isAllDay()) {
            String s = str(body.get("start"), null);
            String en = str(body.get("end"), null);
            if (s == null && e.getStartAt() != null) s = e.getStartAt().toString();
            if (en == null && e.getEndAt() != null) {
                en = e.isAllDay() ? e.getEndAt().toLocalDate().minusDays(1).toString() : e.getEndAt().toString();
            }
            if (s == null) throw bad("Choose when it starts.");
            LocalDateTime start;
            LocalDateTime end;
            if (allDay) {
                LocalDate first = parseDay(s, "start");
                LocalDate last = en == null ? first : parseDay(en, "end");
                if (last.isBefore(first)) throw bad("The last day cannot be before the first day.");
                start = first.atStartOfDay();
                end = last.plusDays(1).atStartOfDay();
            } else {
                start = parseTime(s, "start");
                end = en == null ? start.plusHours(1) : parseTime(en, "end");
                if (!end.isAfter(start)) throw bad("It must end after it starts.");
            }
            if (start.plusDays(31).isBefore(end)) throw bad("An event can last 31 days at most.");
            e.setAllDay(allDay);
            e.setStartAt(start);
            e.setEndAt(end);
        }

        // who is invited
        boolean everyone = body.containsKey("everyone") ? truthy(body.get("everyone")) : e.isEveryone();
        if (type != CalendarEvent.Type.MEETING && !body.containsKey("unitIds") && e.getUnitIds().isEmpty()) everyone = true;
        if (type == CalendarEvent.Type.HOLIDAY) everyone = true;
        if (everyone && !manager) throw new AuthException(HttpStatus.FORBIDDEN, "Only HR can invite the whole company.");
        e.setEveryone(everyone);

        if (body.containsKey("attendeeIds")) {
            Set<Long> ids = longs(body.get("attendeeIds"));
            ids.forEach(currentCompany::ownUser); // 404 for anyone outside the company
            e.setAttendeeIds(new LinkedHashSet<>(ids));
        }
        if (body.containsKey("unitIds")) {
            Set<Long> ids = longs(body.get("unitIds"));
            ids.forEach(id -> org.ownUnit(e.getOrgId(), id));
            e.setUnitIds(new LinkedHashSet<>(ids));
        }
        // no invitees is allowed: the organizer always sees their own event (a personal reminder)
    }

    private boolean sees(CalendarEvent e, User me, Set<Long> myUnits) {
        if (e.isEveryone() || Objects.equals(e.getOrganizerId(), me.getId())) return true;
        if (e.getAttendeeIds().contains(me.getId())) return true;
        return e.getUnitIds().stream().anyMatch(myUnits::contains);
    }

    private void requireCanEdit(CalendarEvent e, User me) {
        boolean manager = canManage();
        if (manager) return;
        if (!Objects.equals(e.getOrganizerId(), me.getId())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only the organiser or HR can change this.");
        }
    }

    /** HR, or a role with the calendar permission. */
    private boolean canManage() {
        // has() checks without throwing: an exception thrown through the transactional
        // proxy would mark this read's transaction rollback-only and turn it into a 500.
        return roleService.has(PERM_CALENDAR);
    }

    private Set<Long> myUnitAndAncestors(User me, String orgId) {
        Department d = me.getDepartment();
        if (d == null) return Set.of();
        OrgSupport.Tree tree = org.tree(orgId);
        Set<Long> s = new HashSet<>(OrgTreeRules.ancestors(tree.parentOf, d.getId()));
        s.add(d.getId());
        return s;
    }

    private CalendarEvent own(Long id) {
        return repository.findByIdAndOrgId(id, currentCompany.id()).orElseThrow(CalendarService::notFound);
    }

    // ------------------------------------------------------------------ view

    /** Names and photos of the company's people and units, loaded once per request. */
    private final class Lookup {
        final Map<Long, User> people;
        final Map<Long, Department> units;

        Lookup(String orgId) {
            people = currentCompany.ownUsers().stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
            units = org.units(orgId).stream().collect(Collectors.toMap(Department::getId, d -> d, (a, b) -> a));
        }

        Map<String, Object> person(Long id) {
            User u = people.get(id);
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("id", id);
            p.put("name", u == null ? "Former employee" : displayName(u));
            p.put("photo", u == null ? null : u.getProfilePhoto());
            return p;
        }
    }

    private Map<String, Object> view(CalendarEvent e, User me, boolean manager, Lookup lookup) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("type", e.getType().name());
        m.put("title", e.getTitle());
        m.put("description", e.getDescription());
        m.put("location", e.getLocation());
        m.put("meetingLink", e.getMeetingLink());
        m.put("start", e.getStartAt().toString());
        m.put("end", e.getEndAt().toString());
        m.put("allDay", e.isAllDay());
        m.put("everyone", e.isEveryone());
        m.put("organizer", lookup.person(e.getOrganizerId()));
        m.put("attendees", e.getAttendeeIds().stream().map(lookup::person).toList());
        m.put("units", e.getUnitIds().stream()
                .filter(lookup.units::containsKey)
                .map(id -> {
                    Department d = lookup.units.get(id);
                    Map<String, Object> u = new LinkedHashMap<>();
                    u.put("id", id);
                    u.put("name", d.getName());
                    u.put("type", d.getUnitTypeOrDefault().name());
                    return u;
                })
                .toList());
        boolean organizer = Objects.equals(e.getOrganizerId(), me.getId());
        m.put("mine", organizer);
        m.put("invited", e.isEveryone() || e.getAttendeeIds().contains(me.getId()));
        m.put("canEdit", manager || organizer);
        return m;
    }

    // ------------------------------------------------------------------ helpers

    private static String displayName(User u) {
        return nvl(u.getFullName(), nvl(u.getName(), u.getLoginId()));
    }

    private static LocalDate parseDay(String s, String field) {
        if (s == null || s.isBlank()) throw bad("\"" + field + "\" is required (yyyy-MM-dd).");
        try {
            return LocalDate.parse(s.trim().substring(0, Math.min(10, s.trim().length())));
        } catch (DateTimeParseException ex) {
            throw bad("\"" + field + "\" must be a date like 2026-12-31.");
        }
    }

    private static LocalDateTime parseTime(String s, String field) {
        try {
            String v = s.trim();
            if (v.length() == 10) return LocalDate.parse(v).atStartOfDay();
            if (v.endsWith("Z")) v = v.substring(0, v.length() - 1);
            if (v.length() > 19) v = v.substring(0, 19);
            return LocalDateTime.parse(v);
        } catch (DateTimeParseException ex) {
            throw bad("\"" + field + "\" must be a date and time like 2026-12-31T09:30.");
        }
    }

    private static Set<Long> longs(Object raw) {
        Set<Long> out = new LinkedHashSet<>();
        if (raw instanceof Collection<?> c) {
            for (Object o : c) {
                if (o == null) continue;
                try {
                    out.add(Long.valueOf(o.toString()));
                } catch (NumberFormatException ex) {
                    throw bad("Invalid id: " + o);
                }
            }
        } else if (raw != null) {
            throw bad("Expected a list of ids.");
        }
        if (out.size() > 500) throw bad("Invite at most 500 people or units; invite whole units instead.");
        return out;
    }

    private static boolean truthy(Object o) {
        return o != null && (Boolean.TRUE.equals(o) || "true".equalsIgnoreCase(o.toString()));
    }

    private static String str(Object o, String def) {
        if (o == null) return def;
        String s = o.toString();
        return s.isBlank() ? def : s;
    }

    private static String limit(String s, int max, String field) {
        if (s == null) return null;
        String v = s.trim();
        if (v.isEmpty()) return null;
        if (v.length() > max) throw bad("The " + field + " is too long (" + max + " characters at most).");
        return v;
    }

    private static String nvl(String a, String b) {
        return a == null || a.isBlank() ? b : a;
    }

    private static AuthException bad(String message) {
        return new AuthException(HttpStatus.BAD_REQUEST, message);
    }

    private static AuthException notFound() {
        return new AuthException(HttpStatus.NOT_FOUND, "Event not found.");
    }
}
