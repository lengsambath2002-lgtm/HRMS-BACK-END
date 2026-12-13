package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.ProfileChangeRequest;
import com.kosign.bizweb_lms.employee.model.ProfileChangeRequest.Status;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.TopikLevel;
import com.kosign.bizweb_lms.employee.repository.ProfileChangeRequestRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Employee self-service profile, the way most HR systems split it:
 * <ul>
 *   <li>contact details the employee changes directly (phone, address, emergency contact, photo);</li>
 *   <li>personal details HR must confirm (legal names, gender, date of birth, email, education, TOPIK):
 *       the employee sends a change request, HR approves or rejects it;</li>
 *   <li>job details only HR changes (position, department, hire date, employee ID, contract) - read-only here.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    /** changed directly by the employee */
    public static final List<String> FREE_FIELDS =
            List.of("phone", "address", "emergencyContactName", "emergencyContactPhone", "profilePhoto");

    /** changed by the employee only after HR confirms */
    public static final List<String> CHECKED_FIELDS =
            List.of("fullName", "khmerName", "koreanName", "gender", "dateOfBirth", "email", "edu", "topikLevel");

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9 ()\\-]{6,40}$");

    private final UserService userService;
    private final UserRepository userRepository;
    private final ProfileChangeRequestRepository changes;

    // ───────────── employee ─────────────

    public Map<String, Object> myProfile() {
        User me = signedIn();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("profile", view(me));
        out.put("freeFields", FREE_FIELDS);
        out.put("checkedFields", CHECKED_FIELDS);
        out.put("changes", changes.findByUser_IdOrderByCreatedAtDesc(me.getId()).stream()
                .limit(30).map(this::changeView).toList());
        return out;
    }

    /** Contact details: saved straight away. Only the given keys change; blank clears the value. */
    @Transactional
    public Map<String, Object> updateContact(Map<String, String> body) {
        User me = signedIn();
        if (body == null || body.isEmpty()) throw bad("Nothing to save.");
        for (Map.Entry<String, String> e : body.entrySet()) {
            String field = e.getKey();
            if (!FREE_FIELDS.contains(field)) {
                throw bad(CHECKED_FIELDS.contains(field)
                        ? "HR must confirm a change to " + field + ". Send a change request instead."
                        : "This detail is managed by HR.");
            }
            String v = clean(e.getValue(), 300);
            switch (field) {
                case "phone" -> me.setPhone(checkPhone(v));
                case "emergencyContactPhone" -> me.setEmergencyContactPhone(checkPhone(v));
                case "address" -> me.setAddress(v);
                case "emergencyContactName" -> me.setEmergencyContactName(clean(v, 120));
                case "profilePhoto" -> {
                    // only a file uploaded to this server (POST /files/upload)
                    if (v != null && !v.contains("/files/")) throw bad("Upload the photo first.");
                    me.setProfilePhoto(v);
                }
                default -> throw bad("Unknown field.");
            }
        }
        me.setUpdatedAt(LocalDate.now());
        me.setUpdatedBy(me);
        userRepository.save(me);
        return myProfile();
    }

    /**
     * Personal details: one PENDING request per field. Asking again for the same field replaces the earlier
     * pending request. Values equal to the current ones are ignored.
     */
    @Transactional
    public Map<String, Object> requestChanges(Map<String, String> fields, String note) {
        User me = signedIn();
        if (fields == null || fields.isEmpty()) throw bad("Nothing to change.");
        int made = 0;
        for (Map.Entry<String, String> e : fields.entrySet()) {
            String field = e.getKey();
            if (!CHECKED_FIELDS.contains(field)) {
                throw bad(FREE_FIELDS.contains(field)
                        ? "You can change " + field + " yourself."
                        : "This detail is managed by HR.");
            }
            String v = validate(field, clean(e.getValue(), 300), me);
            String old = current(me, field);
            if (Objects.equals(blankToNull(old), v)) continue;
            for (ProfileChangeRequest p : changes.findByUser_IdAndFieldAndStatus(me.getId(), field, Status.PENDING)) {
                p.setStatus(Status.WITHDRAWN);
                p.setDecidedAt(LocalDateTime.now());
                p.setDecisionNote("Replaced by a newer request");
            }
            ProfileChangeRequest r = new ProfileChangeRequest();
            r.setUser(me);
            r.setField(field);
            r.setOldValue(clean(old, 300));
            r.setNewValue(v);
            r.setNote(clean(note, 300));
            r.setStatus(Status.PENDING);
            r.setCreatedAt(LocalDateTime.now());
            changes.save(r);
            made++;
        }
        if (made == 0) throw bad("These are already your current details.");
        return myProfile();
    }

    @Transactional
    public Map<String, Object> withdraw(Long id) {
        User me = signedIn();
        ProfileChangeRequest r = changes.findById(id)
                .filter(p -> p.getUser().getId().equals(me.getId()))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Change request not found."));
        if (r.getStatus() != Status.PENDING) throw new AuthException(HttpStatus.CONFLICT, "HR already decided this request.");
        r.setStatus(Status.WITHDRAWN);
        r.setDecidedAt(LocalDateTime.now());
        return myProfile();
    }

    // ───────────── HR ─────────────

    public List<Map<String, Object>> companyRequests(String status) {
        User hr = requireHr();
        Status s = null;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            try {
                s = Status.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw bad("Unknown status.");
            }
        }
        return changes.findForCompany(hr.getOrganization().getId(), s).stream().limit(500).map(p -> {
            Map<String, Object> m = changeView(p);
            User u = p.getUser();
            m.put("employee", Map.of(
                    "id", u.getId(),
                    "loginId", nz(u.getLoginId()),
                    "name", nz(u.getFullName() != null ? u.getFullName() : u.getName()),
                    "internalId", nz(u.getInternalId()),
                    "department", u.getDepartment() != null ? nz(u.getDepartment().getName()) : "",
                    "position", nz(u.getPosition())));
            return m;
        }).toList();
    }

    public long pendingCount() {
        User hr = requireHr();
        return changes.countByUser_Organization_IdAndStatus(hr.getOrganization().getId(), Status.PENDING);
    }

    /** HR approves (the value is applied to the employee) or rejects a request. */
    @Transactional
    public Map<String, Object> decide(Long id, boolean approve, String decisionNote) {
        User hr = requireHr();
        ProfileChangeRequest r = changes.findById(id)
                .filter(p -> p.getUser().getOrganization() != null
                        && hr.getOrganization().getId().equals(p.getUser().getOrganization().getId()))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Change request not found."));
        if (r.getStatus() != Status.PENDING) throw new AuthException(HttpStatus.CONFLICT, "This request is already closed.");
        if (!approve && (decisionNote == null || decisionNote.isBlank()))
            throw bad("Tell the employee why the change is rejected.");
        if (approve) {
            User u = r.getUser();
            String v = validate(r.getField(), r.getNewValue(), u); // the value may have become invalid meanwhile
            apply(u, r.getField(), v);
            u.setUpdatedAt(LocalDate.now());
            u.setUpdatedBy(hr);
            userRepository.save(u);
        }
        r.setStatus(approve ? Status.APPROVED : Status.REJECTED);
        r.setDecidedBy(hr);
        r.setDecidedAt(LocalDateTime.now());
        r.setDecisionNote(clean(decisionNote, 300));
        changes.save(r);
        return changeView(r);
    }

    // ───────────── helpers ─────────────

    private User signedIn() {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        return me;
    }

    private User requireHr() {
        User me = signedIn();
        if (me.getRoles() == null || !me.getRoles().contains(Role.HR_ADMIN))
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can review profile changes.");
        return me;
    }

    private Map<String, Object> view(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("loginId", u.getLoginId());
        m.put("name", u.getName());
        for (String f : CHECKED_FIELDS) m.put(f, current(u, f));
        m.put("phone", u.getPhone());
        m.put("address", u.getAddress());
        m.put("emergencyContactName", u.getEmergencyContactName());
        m.put("emergencyContactPhone", u.getEmergencyContactPhone());
        m.put("profilePhoto", u.getProfilePhoto());
        // job details: HR only
        m.put("position", u.getPosition());
        m.put("department", u.getDepartment() != null ? u.getDepartment().getName() : null);
        m.put("internalId", u.getInternalId());
        m.put("hiredDate", u.getHiredDate());
        m.put("jobType", u.getJobType());
        m.put("contract", u.getContract() != null ? u.getContract().getName() : null);
        return m;
    }

    private Map<String, Object> changeView(ProfileChangeRequest p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("field", p.getField());
        m.put("oldValue", p.getOldValue());
        m.put("newValue", p.getNewValue());
        m.put("note", p.getNote());
        m.put("status", p.getStatus().name());
        m.put("createdAt", p.getCreatedAt());
        m.put("decidedAt", p.getDecidedAt());
        m.put("decisionNote", p.getDecisionNote());
        m.put("decidedBy", p.getDecidedBy() != null
                ? nz(p.getDecidedBy().getFullName() != null ? p.getDecidedBy().getFullName() : p.getDecidedBy().getName())
                : null);
        return m;
    }

    private static String current(User u, String field) {
        return switch (field) {
            case "fullName" -> u.getFullName();
            case "khmerName" -> u.getKhmerName();
            case "koreanName" -> u.getKoreanName();
            case "gender" -> u.getGender();
            case "dateOfBirth" -> u.getDateOfBirth() == null ? null : u.getDateOfBirth().split("T")[0];
            case "email" -> u.getEmail();
            case "edu" -> u.getEdu();
            case "topikLevel" -> u.getTopikLevel() == null ? null : u.getTopikLevel().name();
            default -> null;
        };
    }

    private static void apply(User u, String field, String v) {
        switch (field) {
            case "fullName" -> {
                u.setFullName(v);
                u.setName(v); // the display name follows the legal name
            }
            case "khmerName" -> u.setKhmerName(v);
            case "koreanName" -> u.setKoreanName(v);
            case "gender" -> u.setGender(v);
            case "dateOfBirth" -> u.setDateOfBirth(v);
            case "email" -> u.setEmail(v);
            case "edu" -> u.setEdu(v);
            case "topikLevel" -> u.setTopikLevel(v == null ? null : TopikLevel.valueOf(v));
            default -> throw bad("Unknown field.");
        }
    }

    /** Checks a requested value; returns it normalised (null = clear). */
    private String validate(String field, String v, User owner) {
        switch (field) {
            case "fullName" -> {
                if (v == null || v.length() < 2) throw bad("Enter your full name.");
            }
            case "email" -> {
                if (v == null || !EMAIL.matcher(v).matches()) throw bad("Enter a valid email address.");
                v = v.toLowerCase(Locale.ROOT);
                String email = v;
                boolean taken = userRepository.findByOrganization_Id(owner.getOrganization().getId()).stream()
                        .anyMatch(o -> !o.getId().equals(owner.getId()) && email.equalsIgnoreCase(o.getEmail()));
                if (taken) throw new AuthException(HttpStatus.CONFLICT, "Another employee already uses this email.");
            }
            case "dateOfBirth" -> {
                if (v != null) {
                    try {
                        LocalDate d = LocalDate.parse(v);
                        if (d.isAfter(LocalDate.now().minusYears(14)) || d.isBefore(LocalDate.now().minusYears(100)))
                            throw bad("Check the date of birth.");
                    } catch (DateTimeParseException e) {
                        throw bad("Use the date format YYYY-MM-DD.");
                    }
                }
            }
            case "topikLevel" -> {
                if (v != null) {
                    try {
                        TopikLevel.valueOf(v);
                    } catch (IllegalArgumentException e) {
                        throw bad("Unknown TOPIK level.");
                    }
                }
            }
            default -> {
                if (v != null && v.length() > 120) throw bad("That is too long.");
            }
        }
        return v;
    }

    private static String checkPhone(String v) {
        if (v != null && !PHONE.matcher(v).matches()) throw bad("Enter a valid phone number.");
        return v;
    }

    private static String clean(String v, int max) {
        if (v == null) return null;
        String t = v.trim();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    private static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }
}
