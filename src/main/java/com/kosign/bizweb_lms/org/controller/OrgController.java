package com.kosign.bizweb_lms.org.controller;

import com.kosign.bizweb_lms.org.service.ApprovalWorkflowService;
import com.kosign.bizweb_lms.org.service.AssignmentService;
import com.kosign.bizweb_lms.org.service.JobCatalogService;
import com.kosign.bizweb_lms.org.service.OrgScope;
import com.kosign.bizweb_lms.org.service.OrgUnitService;
import com.kosign.bizweb_lms.org.service.ReportingService;

import com.kosign.bizweb_lms.common.response.ApiResponse;import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Organization structure of the signed-in company: units (drag-and-drop tree), members, heads,
 * org chart, job levels, career grades, positions, assignments, reporting lines, approval
 * workflows and delegations. Reads are open to the company's members (lists of people follow the
 * reader's role scope); changes need the matching permission.
 */
@RestController
@RequestMapping("/admin/org")
@RequiredArgsConstructor
@Tag(name = "Organization structure")
public class OrgController {

    private final OrgUnitService units;
    private final JobCatalogService jobs;
    private final AssignmentService assignments;
    private final ReportingService reporting;
    private final ApprovalWorkflowService workflows;
    private final OrgScope scope;

    // ------------------------------------------------------------------ overview

    @GetMapping("/summary")
    @Operation(summary = "Dashboard numbers: employees, units, vacancies, recent changes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> summary() {
        return ok(reporting.summary());
    }

    @GetMapping("/unit-types")
    @Operation(summary = "Unit types from Group to Team, in order")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> unitTypes() {
        return ok(units.unitTypes());
    }

    @GetMapping("/my-scope")
    @Operation(summary = "How much of the organization the signed-in user can see")
    public ResponseEntity<ApiResponse<Map<String, Object>>> myScope() {
        OrgScope.Reach r = scope.mine();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scope", r.scope().name());
        m.put("everyone", r.everyone());
        m.put("unitIds", r.unitIds());
        m.put("userCount", r.userIds() == null ? null : r.userIds().size());
        return ok(m);
    }

    // ------------------------------------------------------------------ units

    @GetMapping("/units")
    @Operation(summary = "All units (flat, with parentId), counts, heads and the company")
    public ResponseEntity<ApiResponse<Map<String, Object>>> tree() {
        return ok(units.tree());
    }

    @PostMapping("/units")
    @Operation(summary = "Create a unit: name, unitType, parentId, code, description, headUserId")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok(units.create(body), "Unit created.");
    }

    @PutMapping("/units/{id}")
    @Operation(summary = "Edit a unit (any of name, code, unitType, description, active, headUserId)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(units.update(id, body), "Unit updated.");
    }

    @PutMapping("/units/{id}/move")
    @Operation(summary = "Drag-and-drop a unit: parentId (null = top level) and index among its new siblings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> move(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long parentId = body.get("parentId") == null || "null".equals(String.valueOf(body.get("parentId")))
                ? null : Long.valueOf(body.get("parentId").toString());
        Integer index = body.get("index") == null ? null : Integer.valueOf(body.get("index").toString());
        return ok(units.move(id, parentId, index), "Unit moved.");
    }

    @DeleteMapping("/units/{id}")
    @Operation(summary = "Delete an empty unit (no sub-units, people or positions)")
    public ResponseEntity<ApiResponse<Object>> delete(@PathVariable Long id) {
        units.delete(id);
        return ok(null, "Unit deleted.");
    }

    @PutMapping("/units/{id}/head")
    @Operation(summary = "Set the head of a unit (userId, null to clear); people below then report to the head")
    public ResponseEntity<ApiResponse<Map<String, Object>>> head(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object v = body.get("userId");
        Long userId = v == null || v.toString().isBlank() || "null".equals(v.toString()) ? null : Long.valueOf(v.toString());
        return ok(units.setHead(id, userId), "Head updated.");
    }

    @GetMapping("/units/{id}/members")
    @Operation(summary = "People of a unit; includeSubUnits for the whole branch")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> members(@PathVariable Long id,
                                                                          @RequestParam(defaultValue = "false") boolean includeSubUnits) {
        return ok(scope.filter(units.members(id, includeSubUnits), m -> (Long) m.get("id")));
    }

    @PostMapping("/units/{id}/members")
    @Operation(summary = "Drag people into a unit: userIds, effectiveDate (optional), reason (optional)")
    @SuppressWarnings("unchecked")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> addMembers(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        List<Long> ids = new ArrayList<>();
        Object raw = body.get("userIds");
        if (raw instanceof Collection<?> c) for (Object o : c) ids.add(Long.valueOf(o.toString()));
        LocalDate day = body.get("effectiveDate") == null || body.get("effectiveDate").toString().isBlank() ? null
                : LocalDate.parse(body.get("effectiveDate").toString().substring(0, 10));
        String reason = body.get("reason") == null ? null : body.get("reason").toString();
        return ok(units.addMembers(id, ids, day, reason), "Moved " + ids.size() + " employee(s).");
    }

    @GetMapping("/unassigned")
    @Operation(summary = "People who are in no unit")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> unassigned() {
        return ok(scope.filter(units.members(null, false), m -> (Long) m.get("id")));
    }

    @GetMapping("/people")
    @Operation(summary = "Employees with their unit, for pickers and the drag list (q filters)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> people(@RequestParam(required = false) String q) {
        return ok(scope.filter(units.people(q), m -> (Long) m.get("id")));
    }

    @GetMapping("/chart")
    @Operation(summary = "Org chart: nested units with heads (and members when withMembers)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> chart(@RequestParam(defaultValue = "false") boolean withMembers) {
        return ok(units.chart(withMembers));
    }

    // ------------------------------------------------------------------ jobs

    @GetMapping("/job-levels")
    public ResponseEntity<ApiResponse<Object>> levels() {
        return ok(jobs.levels());
    }

    @PostMapping("/job-levels")
    public ResponseEntity<ApiResponse<Object>> createLevel(@RequestBody Map<String, Object> body) {
        return ok(jobs.saveLevel(null, body), "Job level added.");
    }

    @PutMapping("/job-levels/{id}")
    public ResponseEntity<ApiResponse<Object>> updateLevel(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(jobs.saveLevel(id, body), "Job level updated.");
    }

    @PutMapping("/job-levels/order")
    @Operation(summary = "Seniority order: ids from most to least senior")
    public ResponseEntity<ApiResponse<Object>> orderLevels(@RequestBody List<Long> ids) {
        return ok(jobs.reorderLevels(ids), "Order saved.");
    }

    @DeleteMapping("/job-levels/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteLevel(@PathVariable Long id) {
        jobs.deleteLevel(id);
        return ok(null, "Job level deleted.");
    }

    @GetMapping("/career-grades")
    public ResponseEntity<ApiResponse<Object>> grades() {
        return ok(jobs.grades());
    }

    @PostMapping("/career-grades")
    public ResponseEntity<ApiResponse<Object>> createGrade(@RequestBody Map<String, Object> body) {
        return ok(jobs.saveGrade(null, body), "Career grade added.");
    }

    @PutMapping("/career-grades/{id}")
    public ResponseEntity<ApiResponse<Object>> updateGrade(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(jobs.saveGrade(id, body), "Career grade updated.");
    }

    @DeleteMapping("/career-grades/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteGrade(@PathVariable Long id) {
        jobs.deleteGrade(id);
        return ok(null, "Career grade deleted.");
    }

    @GetMapping("/positions")
    @Operation(summary = "Job positions with holders and vacancies; unitId filters")
    public ResponseEntity<ApiResponse<Object>> positions(@RequestParam(required = false) Long unitId) {
        return ok(jobs.positions(unitId));
    }

    @PostMapping("/positions")
    public ResponseEntity<ApiResponse<Object>> createPosition(@RequestBody Map<String, Object> body) {
        return ok(jobs.savePosition(null, body), "Position added.");
    }

    @PutMapping("/positions/{id}")
    public ResponseEntity<ApiResponse<Object>> updatePosition(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(jobs.savePosition(id, body), "Position updated.");
    }

    @DeleteMapping("/positions/{id}")
    public ResponseEntity<ApiResponse<Object>> deletePosition(@PathVariable Long id) {
        jobs.deletePosition(id);
        return ok(null, "Position deleted.");
    }

    // ------------------------------------------------------------------ assignments

    @GetMapping("/employees/{userId}/assignments")
    @Operation(summary = "An employee's current assignments and history")
    public ResponseEntity<ApiResponse<Map<String, Object>>> history(@PathVariable Long userId) {
        scope.requireSees(userId);
        return ok(assignments.history(userId));
    }

    @PostMapping("/employees/{userId}/assignments")
    @Operation(summary = "Transfer / promote / change: unitId, positionId, jobLevelId, careerGradeId, reportingManagerId, "
            + "employmentType, effectiveDate, changeType, reason, primary (false = extra assignment)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> change(@PathVariable Long userId, @RequestBody Map<String, Object> body) {
        scope.requireSees(userId);
        return ok(assignments.change(userId, body), "Assignment saved.");
    }

    @PutMapping("/assignments/{id}/end")
    @Operation(summary = "End an assignment: endDate (default today)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> end(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        return ok(assignments.end(id, body == null ? null : body.get("endDate")), "Assignment ended.");
    }

    @GetMapping("/assignments/recent")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> recent(@RequestParam(defaultValue = "20") int limit) {
        return ok(scope.filter(assignments.recent(limit), m -> (Long) m.get("userId")));
    }

    // ------------------------------------------------------------------ reporting

    @GetMapping("/reporting")
    @Operation(summary = "Reporting lines: top people with nested reports")
    public ResponseEntity<ApiResponse<Object>> reportingTree() {
        return ok(reporting.tree());
    }

    @GetMapping("/reporting/{userId}")
    @Operation(summary = "A person's managers up the line and their reports")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportingFor(@PathVariable Long userId) {
        return ok(reporting.forPerson(userId));
    }

    // ------------------------------------------------------------------ workflows

    @GetMapping("/workflows")
    public ResponseEntity<ApiResponse<Object>> workflowList() {
        return ok(workflows.list());
    }

    @PostMapping("/workflows")
    @Operation(summary = "name, requestType, unitId (null = company default), active, steps:[{approverType, approverUserId, unitType}]")
    public ResponseEntity<ApiResponse<Object>> createWorkflow(@RequestBody Map<String, Object> body) {
        return ok(workflows.save(null, body), "Workflow saved.");
    }

    @PutMapping("/workflows/{id}")
    public ResponseEntity<ApiResponse<Object>> updateWorkflow(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(workflows.save(id, body), "Workflow saved.");
    }

    @DeleteMapping("/workflows/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteWorkflow(@PathVariable Long id) {
        workflows.delete(id);
        return ok(null, "Workflow deleted.");
    }

    @GetMapping("/workflows/preview")
    @Operation(summary = "Who would approve this employee's request of this type")
    public ResponseEntity<ApiResponse<Object>> preview(@RequestParam Long userId, @RequestParam(defaultValue = "LEAVE") String requestType) {
        scope.requireSees(userId);
        return ok(workflows.preview(userId, requestType));
    }

    @GetMapping("/delegations")
    public ResponseEntity<ApiResponse<Object>> delegations() {
        return ok(workflows.delegations());
    }

    @PostMapping("/delegations")
    @Operation(summary = "delegatorId (default me), delegateId, startDate, endDate, requestType, reason")
    public ResponseEntity<ApiResponse<Object>> createDelegation(@RequestBody Map<String, Object> body) {
        return ok(workflows.saveDelegation(null, body), "Delegation saved.");
    }

    @PutMapping("/delegations/{id}")
    public ResponseEntity<ApiResponse<Object>> updateDelegation(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(workflows.saveDelegation(id, body), "Delegation saved.");
    }

    @DeleteMapping("/delegations/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteDelegation(@PathVariable Long id) {
        workflows.deleteDelegation(id);
        return ok(null, "Delegation deleted.");
    }

    // ------------------------------------------------------------------ helpers

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload) {
        return ok(payload, "OK");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String message) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
