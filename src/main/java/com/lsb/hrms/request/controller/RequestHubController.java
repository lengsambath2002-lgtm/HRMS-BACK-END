package com.lsb.hrms.request.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lsb.hrms.common.exception.ForbiddenException;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.common.security.ApiAccess;
import com.lsb.hrms.leave.controller.LeaveController;
import com.lsb.hrms.leave.controller.LeaveManagementController;
import com.lsb.hrms.leave.dto.LeaveRequestDTO;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.overtime.controller.OverTimeRequestController;
import com.lsb.hrms.overtime.controller.OvertimeManagementController;
import com.lsb.hrms.overtime.dto.OverTimeRequestDTO;
import com.lsb.hrms.overtime.model.OverTimeStatus;
import com.lsb.hrms.request.service.FormRequestService;
import com.lsb.hrms.request.service.RequestFormService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * One request API and one approval API for every kind of document (phase 1 of the "doc-id" plan in
 * docs/reports/ui-ux-api-audit-2026-12-21.md).
 *
 * <p>A document type ({@code docId}) is {@code leave}, {@code overtime}, {@code forms} (every HR form) or
 * {@code form:<id>} (one HR form). For now each call is handed to the code that already serves that
 * kind, so answers, checks and notifications are exactly the old endpoints'; the old endpoints stay
 * until the frontend and the apps no longer call them. Approval calls for leave and overtime are
 * first checked with the same rule the request filter applies to {@code /team/...} (see
 * {@link ApiAccess}), because this path is not under {@code /team}.
 */
@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
@Tag(name = "Requests and approvals", description = "One API for leave, overtime and HR forms, chosen by docId")
public class RequestHubController {

    static final String LEAVE = "leave";
    static final String OVERTIME = "overtime";
    static final String FORMS = "forms";
    static final String FORM_PREFIX = "form:";

    private final LeaveController leave;
    private final LeaveManagementController leaveTeam;
    private final OverTimeRequestController overtime;
    private final OvertimeManagementController overtimeTeam;
    private final RequestFormController formApi;
    private final RequestFormService forms;
    private final FormRequestService formRequests;
    private final ApiAccess access;
    private final ObjectMapper json;

    // ------------------------------------------------------------------ document types

    @GetMapping("/docs")
    @Operation(summary = "Document types I can send: leave, overtime and my company's active HR forms",
            description = "[{docId, kind, name, form?}] where form is the HR form with its fields (as GET /v1/request-forms).")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> docs() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(doc(LEAVE, "LEAVE", "Leave", null));
        out.add(doc(OVERTIME, "OVERTIME", "Overtime", null));
        for (Map<String, Object> f : forms.active())
            out.add(doc(FORM_PREFIX + f.get("id"), String.valueOf(f.get("kind")), String.valueOf(f.get("name")), f));
        return ok(out);
    }

    // ------------------------------------------------------------------ my requests

    @PostMapping("/requests")
    @Operation(summary = "Send a request: {docId, values}",
            description = "values is what the document needs: for leave the body of POST /leave/request, for overtime "
                    + "the body of POST /overtime/request, for form:<id> the form's {fieldKey: value}.")
    public ResponseEntity<?> send(@RequestBody Map<String, Object> body) throws Exception {
        String docId = docId(body.get("docId"));
        Object values = body.get("values") == null ? Map.of() : body.get("values");
        return switch (kindOf(docId)) {
            case LEAVE -> leave.requestLeave(json.convertValue(values, LeaveRequestDTO.class));
            case OVERTIME -> overtime.requestOverTime(json.convertValue(values, OverTimeRequestDTO.class));
            default -> {
                Map<String, Object> form = new HashMap<>();
                form.put("formId", formId(docId));
                form.put("values", values);
                yield formApi.submit(form);
            }
        };
    }

    @GetMapping("/requests/mine")
    @Operation(summary = "My requests of one document type",
            description = "leave / overtime: startDate, endDate, page, size, sortDirection as the old lists, with their "
                    + "status counts. forms / form:<id>: every request I sent (no paging yet).")
    public ResponseEntity<?> mine(@RequestParam String docId,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(defaultValue = "DESC") String sortDirection) throws Exception {
        String d = docId(docId);
        return switch (kindOf(d)) {
            case LEAVE -> leave.getUserLeaves(need(startDate, "startDate"), need(endDate, "endDate"), page, size, sortDirection);
            case OVERTIME -> overtime.getUserOvertimeRequests(need(startDate, "startDate"), need(endDate, "endDate"), page, size, sortDirection);
            default -> ok(onlyForm(formRequests.mine(), d));
        };
    }

    @GetMapping("/requests/{id}")
    @Operation(summary = "One request with its approvers (its sender, an approver, or HR)")
    public ResponseEntity<?> detail(@PathVariable Long id, @RequestParam String docId) throws Exception {
        String d = docId(docId);
        return switch (kindOf(d)) {
            case LEAVE -> leave.getLeaveById(id);
            case OVERTIME -> overtime.getOverTimeRequestByOverTimeRequestIdAndUserLogIn(id);
            default -> formApi.detail(id);
        };
    }

    @PostMapping("/requests/{id}/cancel")
    @Operation(summary = "Withdraw my request before the final approval")
    public ResponseEntity<?> cancel(@PathVariable Long id, @RequestParam String docId) {
        String d = docId(docId);
        return switch (kindOf(d)) {
            case LEAVE -> leave.cancelMyLeave(id);
            case OVERTIME -> overtime.cancelMyOvertime(id);
            default -> formApi.cancel(id);
        };
    }

    // ------------------------------------------------------------------ approvals

    @GetMapping("/approvals")
    @Operation(summary = "Requests I approve, of one document type (HR: the whole company)",
            description = "leave / overtime: startDate, endDate, page, size, sortDirection, dvsn_CD as /team/leave-requests "
                    + "and /team/overtime-requests, with their status counts. forms / form:<id>: status OPEN | DONE | "
                    + "APPROVED | REJECTED | CANCELLED | ALL.")
    public ResponseEntity<?> approvals(@RequestParam String docId,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       @RequestParam(defaultValue = "DESC") String sortDirection,
                                       @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsnCd,
                                       @RequestParam(required = false) String status) {
        String d = docId(docId);
        return switch (kindOf(d)) {
            case LEAVE -> {
                mayOpen("/team/leave-requests", "GET");
                yield leaveTeam.getAllLeaveRequest(need(startDate, "startDate"), need(endDate, "endDate"), page, size, sortDirection, dvsnCd);
            }
            case OVERTIME -> {
                mayOpen("/team/overtime-requests", "GET");
                yield overtimeTeam.findAllOvertimeRequest(need(startDate, "startDate"), need(endDate, "endDate"), page, size, sortDirection, dvsnCd);
            }
            default -> formApi.review(status, d.equals(FORMS) ? null : formId(d));
        };
    }

    @PostMapping("/approvals/{id}/decide")
    @Operation(summary = "Approve or reject one request: {docId, decision: APPROVED | REJECTED, comment}",
            description = "The comment is kept for HR forms only (leave and overtime have no place for it yet).")
    public ResponseEntity<?> decide(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String d = docId(body.get("docId"));
        if (!kindOf(d).equals(LEAVE) && !kindOf(d).equals(OVERTIME))
            return formApi.decide(id, body);
        return decideTeam(d, List.of(id), body.get("decision"));
    }

    @PostMapping("/approvals/decide")
    @Operation(summary = "The same decision on several requests of one document type: {docId, ids, decision, comment}",
            description = "HR forms answer {ok, failed} per request; leave and overtime are decided together or not at all.")
    public ResponseEntity<?> decideMany(@RequestBody Map<String, Object> body) {
        String d = docId(body.get("docId"));
        if (!kindOf(d).equals(LEAVE) && !kindOf(d).equals(OVERTIME))
            return formApi.decideMany(body);
        List<Long> ids = body.get("ids") instanceof List<?> l
                ? l.stream().filter(o -> o instanceof Number).map(o -> ((Number) o).longValue()).toList() : List.of();
        if (ids.isEmpty()) throw new IllegalArgumentException("Choose at least one request.");
        return decideTeam(d, ids, body.get("decision"));
    }

    private ResponseEntity<?> decideTeam(String docId, List<Long> ids, Object decision) {
        boolean approve = approve(decision);
        if (docId.equals(LEAVE)) {
            mayOpen("/team/leave-requests/" + ids.get(0) + "/status/ACCEPTED", "PUT");
            return leaveTeam.updateStatus(approve ? LeaveStatus.ACCEPTED : LeaveStatus.REJECTED, ids);
        }
        mayOpen("/team/overtime-requests/" + ids.get(0) + "/status/ACCEPTED", "PUT");
        return overtimeTeam.updateOverTimeRequest(approve ? OverTimeStatus.ACCEPTED : OverTimeStatus.REJECTED, ids);
    }

    // ------------------------------------------------------------------ helpers

    /** APPROVED (or the leave/overtime word ACCEPTED) → true, REJECTED → false; anything else is refused. */
    static boolean approve(Object decision) {
        String s = decision == null ? "" : decision.toString().trim().toUpperCase(Locale.ROOT);
        if (s.equals("APPROVED") || s.equals("ACCEPTED")) return true;
        if (s.equals("REJECTED")) return false;
        throw new IllegalArgumentException("decision must be APPROVED or REJECTED.");
    }

    /** The docId, checked: leave, overtime, forms or form:&lt;number&gt;. */
    static String docId(Object raw) {
        String d = raw == null ? "" : raw.toString().trim().toLowerCase(Locale.ROOT);
        if (d.equals(LEAVE) || d.equals(OVERTIME) || d.equals(FORMS)) return d;
        if (d.startsWith(FORM_PREFIX) && d.substring(FORM_PREFIX.length()).matches("\\d{1,18}")) return d;
        throw new IllegalArgumentException("docId must be leave, overtime, forms or form:<id>.");
    }

    /** leave, overtime, or forms (for forms and form:&lt;id&gt;). */
    static String kindOf(String docId) {
        return docId.equals(LEAVE) || docId.equals(OVERTIME) ? docId : FORMS;
    }

    static Long formId(String docId) {
        if (!docId.startsWith(FORM_PREFIX)) throw new IllegalArgumentException("Choose one form: docId form:<id>.");
        return Long.parseLong(docId.substring(FORM_PREFIX.length()));
    }

    private static List<Map<String, Object>> onlyForm(List<Map<String, Object>> rows, String docId) {
        if (docId.equals(FORMS)) return rows;
        Long id = formId(docId);
        return rows.stream().filter(r -> r.get("formId") instanceof Number n && n.longValue() == id).toList();
    }

    private void mayOpen(String path, String method) {
        if (!access.allows(path, method)) throw new ForbiddenException("Access Denied");
    }

    private static <T> T need(T value, String name) {
        if (value == null) throw new IllegalArgumentException(name + " is required.");
        return value;
    }

    private static Map<String, Object> doc(String docId, String kind, String name, Map<String, Object> form) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("docId", docId);
        m.put("kind", kind);
        m.put("name", name);
        if (form != null) m.put("form", form);
        return m;
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", payload, LocalDateTime.now()));
    }
}
