package com.lsb.hrms.request.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lsb.hrms.board.service.BoardNotifier;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.dto.ManagerDto;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.ApprovalWorkflow;
import com.lsb.hrms.org.service.FindLevelManager;
import com.lsb.hrms.request.model.FormRequest;
import com.lsb.hrms.request.model.FormRequest.Status;
import com.lsb.hrms.request.model.FormRequestStep;
import com.lsb.hrms.request.model.RequestForm;
import com.lsb.hrms.request.repository.FormRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Filled-in request forms: an employee sends one, its approvers decide one level after another, and the
 * employee hears the outcome. Approvers come from the company's approval workflow (HR request; Attendance for
 * corrections), else the employee's managers, else HR (see {@link FindLevelManager#getApprovers}).
 * HR admins may decide any open request of the company. An approved attendance correction fixes that day.
 */
@Service
@RequiredArgsConstructor
public class FormRequestService {

    public static final String NOTIFY_NEW = "FORM_REQUEST";
    public static final String NOTIFY_DECIDED = "FORM_DECIDED";
    private static final int MAX_LIST = 500;
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final FormRequestRepository requests;
    private final RequestFormService formService;
    private final CurrentCompany currentCompany;
    private final FindLevelManager approvers;
    private final UserRepository userRepository;
    private final AttendanceCorrector corrector;
    private final BoardNotifier notifier;
    private final ObjectMapper json;

    // ------------------------------------------------------------------ employee

    @Transactional
    public Map<String, Object> submit(Map<String, Object> body) {
        User me = currentCompany.user();
        Long formId = body.get("formId") instanceof Number n ? n.longValue() : null;
        if (formId == null) throw FormFields.bad("Choose a form.");
        RequestForm form = formService.own(formId);
        if (!form.isActive()) throw FormFields.bad("This form is no longer used.");
        List<Map<String, Object>> fields = formService.fields(form.getFieldsJson());
        Map<String, Object> values = FormFields.cleanValues(fields,
                body.get("values") instanceof Map<?, ?> m ? cast(m) : Map.of(), form.getKind(), LocalDate.now());

        FormRequest r = new FormRequest();
        r.setOrgId(form.getOrgId());
        r.setForm(form);
        r.setFormName(form.getName());
        r.setFormKind(form.getKind());
        r.setFormColor(form.getColor());
        r.setFieldsJson(form.getFieldsJson());
        r.setValuesJson(write(values));
        r.setUser(me);
        r.setStatus(Status.PENDING);
        r.setSubmittedAt(LocalDateTime.now());
        ApprovalWorkflow.RequestType type = RequestForm.ATTENDANCE_CORRECTION.equals(form.getKind())
                ? ApprovalWorkflow.RequestType.ATTENDANCE : ApprovalWorkflow.RequestType.HR_REQUEST;
        int level = 1;
        Set<Long> seen = new HashSet<>();
        for (ManagerDto a : approvers.getApprovers(me, type)) {
            // never the sender (the HR fallback can name an HR admin's own request to themselves)
            if (a.getManagerId() == null || a.getManagerId().equals(me.getId()) || !seen.add(a.getManagerId())) continue;
            Optional<User> u = userRepository.findById(a.getManagerId()).filter(currentCompany::owns);
            if (u.isEmpty()) continue;
            FormRequestStep s = new FormRequestStep();
            s.setRequest(r);
            s.setLevel(level++);
            s.setApprover(u.get());
            r.getSteps().add(s);
        }
        requests.save(r);
        notifyTurn(r, me);
        return view(r, me);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine() {
        User me = currentCompany.user();
        return requests.findByOrgIdAndUser_IdOrderBySubmittedAtDesc(currentCompany.id(), me.getId(), PageRequest.of(0, MAX_LIST))
                .stream().map(r -> view(r, me)).toList();
    }

    @Transactional
    public Map<String, Object> cancel(Long id) {
        User me = currentCompany.user();
        FormRequest r = own(id);
        if (!r.getUser().getId().equals(me.getId())) throw new AuthException(HttpStatus.FORBIDDEN, "Only the person who sent it can cancel it.");
        if (!r.isOpen()) throw new AuthException(HttpStatus.CONFLICT, "This request has already been decided.");
        r.setStatus(Status.CANCELLED);
        r.setDecidedAt(LocalDateTime.now());
        return view(requests.save(r), me);
    }

    // ------------------------------------------------------------------ approvers

    /** Requests I approve (HR: the whole company). status: OPEN (default), DONE, CANCELLED or ALL. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> review(String status, Long formId) {
        User me = currentCompany.user();
        Collection<Status> statuses = switch (status == null ? "OPEN" : status) {
            case "DONE" -> List.of(Status.APPROVED, Status.REJECTED);
            case "APPROVED" -> List.of(Status.APPROVED);
            case "REJECTED" -> List.of(Status.REJECTED);
            case "CANCELLED" -> List.of(Status.CANCELLED);
            case "ALL" -> EnumSet.allOf(Status.class);
            default -> List.of(Status.PENDING, Status.IN_APPROVAL);
        };
        PageRequest page = PageRequest.of(0, MAX_LIST);
        List<FormRequest> list = isHr(me)
                ? requests.findByOrgIdAndStatusInOrderBySubmittedAtDesc(currentCompany.id(), statuses, page)
                : requests.findForApprover(currentCompany.id(), me.getId(), statuses, page);
        return list.stream()
                .filter(r -> formId == null || (r.getForm() != null && formId.equals(r.getForm().getId())))
                .map(r -> view(r, me)).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Long id) {
        User me = currentCompany.user();
        FormRequest r = own(id);
        boolean mine = r.getUser().getId().equals(me.getId());
        boolean approver = r.getSteps().stream().anyMatch(s -> s.getApprover().getId().equals(me.getId()));
        if (!mine && !approver && !isHr(me)) throw new AuthException(HttpStatus.NOT_FOUND, "Request not found.");
        return view(r, me);
    }

    /** decision: APPROVED or REJECTED; comment optional. */
    @Transactional
    public Map<String, Object> decide(Long id, String decision, String comment) {
        User me = currentCompany.user();
        FormRequest r = own(id);
        decideOne(r, me, decision, comment);
        return view(r, me);
    }

    /** The same decision on several requests; returns which ones could not be decided and why. */
    @Transactional
    public Map<String, Object> decideMany(List<Long> ids, String decision, String comment) {
        User me = currentCompany.user();
        List<Map<String, Object>> failed = new ArrayList<>();
        int ok = 0;
        for (Long id : ids == null ? List.<Long>of() : ids.stream().distinct().limit(200).toList()) {
            try {
                decideOne(own(id), me, decision, comment);
                ok++;
            } catch (AuthException e) {
                failed.add(Map.of("id", id, "error", e.getMessage()));
            }
        }
        return Map.of("ok", ok, "failed", failed);
    }

    private void decideOne(FormRequest r, User me, String decision, String comment) {
        if (!FormRequestStep.APPROVED.equals(decision) && !FormRequestStep.REJECTED.equals(decision))
            throw FormFields.bad("Decide APPROVED or REJECTED.");
        if (!r.isOpen()) throw new AuthException(HttpStatus.CONFLICT, "This request has already been decided.");
        String note = comment == null || comment.isBlank() ? null : comment.trim();
        if (note != null && note.length() > 1000) throw FormFields.bad("The comment may be at most 1000 characters.");
        if (r.getUser().getId().equals(me.getId()))
            throw new AuthException(HttpStatus.FORBIDDEN, "You cannot decide on your own request.");
        FormRequestStep turn = current(r);
        boolean myTurn = turn != null && turn.getApprover().getId().equals(me.getId());
        if (!myTurn && !isHr(me))
            throw new AuthException(HttpStatus.FORBIDDEN, "It is not your turn to decide on this request.");
        LocalDateTime now = LocalDateTime.now();
        if (myTurn) {
            turn.setDecision(decision);
            turn.setComment(note);
            turn.setDecidedAt(now);
        }
        boolean finalStep = !myTurn || current(r) == null; // HR decides for everyone still to come
        if (FormRequestStep.REJECTED.equals(decision) || finalStep) {
            r.setStatus(FormRequestStep.REJECTED.equals(decision) ? Status.REJECTED : Status.APPROVED);
            r.setDecidedAt(now);
            r.setDecidedBy(me);
            r.setDecisionNote(note);
            if (r.getStatus() == Status.APPROVED) applyEffect(r);
            requests.save(r);
            String outcome = r.getStatus() == Status.APPROVED ? "approved" : "rejected";
            notifier.send(NOTIFY_DECIDED, r.getId(), me, List.of(r.getUser()),
                    r.getFormName() + " " + outcome,
                    nameOf(me) + " " + outcome + " your request." + (note == null ? "" : " " + note));
        } else {
            r.setStatus(Status.IN_APPROVAL);
            requests.save(r);
            notifyTurn(r, r.getUser());
        }
    }

    /** What approving does: an attendance correction fixes that day's punches. */
    private void applyEffect(FormRequest r) {
        if (!RequestForm.ATTENDANCE_CORRECTION.equals(r.getFormKind())) return;
        Map<String, Object> v = read(r.getValuesJson());
        LocalDate day = LocalDate.parse(String.valueOf(v.get("date")));
        LocalTime in = v.get("checkIn") == null ? null : LocalTime.parse(String.valueOf(v.get("checkIn")));
        LocalTime out = v.get("checkOut") == null ? null : LocalTime.parse(String.valueOf(v.get("checkOut")));
        r.setAppliedNote(corrector.apply(r.getUser(), day, in, out, "Request #" + r.getId()));
    }

    // ------------------------------------------------------------------ counts

    /** Open requests waiting for me (HR also: those with no approver at all). */
    @Transactional(readOnly = true)
    public long waitingForMe() {
        User me = currentCompany.user();
        boolean hr = isHr(me);
        return requests.findOpen(currentCompany.id()).stream().filter(r -> {
            FormRequestStep turn = current(r);
            if (r.getUser().getId().equals(me.getId())) return false;
            return turn == null ? hr : turn.getApprover().getId().equals(me.getId());
        }).count();
    }

    // ------------------------------------------------------------------ helpers

    private void notifyTurn(FormRequest r, User sender) {
        FormRequestStep turn = current(r);
        List<User> to = turn != null ? List.of(turn.getApprover())
                : userRepository.findByOrganization_IdOrderByIdDesc(r.getOrgId()).stream()
                .filter(this::isHr).filter(u -> !"N".equals(u.getActiveStatus()))
                .filter(u -> !u.getId().equals(r.getUser().getId())).toList();
        notifier.send(NOTIFY_NEW, r.getId(), sender, to, r.getFormName() + " from " + nameOf(r.getUser()),
                nameOf(r.getUser()) + " sent a " + r.getFormName() + " request for your approval.");
    }

    static FormRequestStep current(FormRequest r) {
        return r.getSteps().stream().filter(s -> s.getDecision() == null)
                .min(Comparator.comparingInt(FormRequestStep::getLevel)).orElse(null);
    }

    private FormRequest own(Long id) {
        return requests.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Request not found."));
    }

    private boolean isHr(User u) {
        return u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN);
    }

    private static String nameOf(User u) {
        return u == null ? "" : u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getLoginId();
    }

    Map<String, Object> view(FormRequest r, User me) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("formId", r.getForm() == null ? null : r.getForm().getId());
        m.put("formName", r.getFormName());
        m.put("formKind", r.getFormKind());
        m.put("formColor", r.getFormColor());
        m.put("fields", formService.fields(r.getFieldsJson()));
        m.put("values", read(r.getValuesJson()));
        User u = r.getUser();
        Map<String, Object> who = new LinkedHashMap<>();
        who.put("id", u.getId());
        who.put("fullName", nameOf(u));
        who.put("loginId", u.getLoginId());
        who.put("department", u.getDepartment() == null ? null : u.getDepartment().getName());
        who.put("position", u.getPosition());
        m.put("user", who);
        m.put("status", r.getStatus().name());
        m.put("submittedAt", r.getSubmittedAt());
        m.put("decidedAt", r.getDecidedAt());
        m.put("decidedBy", r.getDecidedBy() == null ? null : nameOf(r.getDecidedBy()));
        m.put("decisionNote", r.getDecisionNote());
        m.put("appliedNote", r.getAppliedNote());
        List<Map<String, Object>> steps = new ArrayList<>();
        for (FormRequestStep s : r.getSteps()) {
            Map<String, Object> sm = new LinkedHashMap<>();
            sm.put("level", s.getLevel());
            sm.put("name", nameOf(s.getApprover()));
            sm.put("loginId", s.getApprover().getLoginId());
            sm.put("decision", s.getDecision());
            sm.put("comment", s.getComment());
            sm.put("decidedAt", s.getDecidedAt());
            steps.add(sm);
        }
        m.put("steps", steps);
        FormRequestStep turn = current(r);
        boolean mine = me != null && u.getId().equals(me.getId());
        boolean myTurn = me != null && turn != null && turn.getApprover().getId().equals(me.getId());
        m.put("mine", mine);
        m.put("canDecide", r.isOpen() && me != null && !mine && (myTurn || isHr(me)));
        m.put("canCancel", r.isOpen() && mine);
        return m;
    }

    private String write(Map<String, Object> v) {
        try {
            return json.writeValueAsString(v);
        } catch (Exception e) {
            throw FormFields.bad("The answers could not be saved.");
        }
    }

    private Map<String, Object> read(String s) {
        try {
            return json.readValue(s, MAP);
        } catch (Exception e) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }
}
