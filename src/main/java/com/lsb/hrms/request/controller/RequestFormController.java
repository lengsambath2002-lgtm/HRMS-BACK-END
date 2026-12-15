package com.lsb.hrms.request.controller;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.request.service.FormRequestService;
import com.lsb.hrms.request.service.RequestFormService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Request forms HR builds (allowance, sport, trip, attendance correction, ...) and the requests sent with them. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Request forms")
public class RequestFormController {

    private final RequestFormService forms;
    private final FormRequestService requests;

    // ------------------------------------------------------------------ forms

    @GetMapping("/v1/request-forms")
    @Operation(summary = "Active forms of my company, to fill in")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> active() {
        return ok(forms.active());
    }

    @GetMapping("/v1/request-forms/all")
    @Operation(summary = "All forms, also inactive ones (needs settings.manage)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> all() {
        return ok(forms.all());
    }

    @PostMapping("/v1/request-forms")
    @Operation(summary = "New form: name, description, icon, color, kind (CUSTOM | ATTENDANCE_CORRECTION), fields (needs settings.manage)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok(forms.save(null, body));
    }

    @PutMapping("/v1/request-forms/{id}")
    @Operation(summary = "Change a form; only the keys sent change (needs settings.manage)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(forms.save(id, body));
    }

    @DeleteMapping("/v1/request-forms/{id}")
    @Operation(summary = "Delete a form; requests already sent keep their copy (needs settings.manage)")
    public ResponseEntity<ApiResponse<Object>> delete(@PathVariable Long id) {
        forms.delete(id);
        return ok(null);
    }

    @PutMapping("/v1/request-forms/order")
    @Operation(summary = "New order of the forms: {ids: [...]} (needs settings.manage)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> reorder(@RequestBody Map<String, List<Long>> body) {
        return ok(forms.reorder(body.get("ids")));
    }

    // ------------------------------------------------------------------ requests

    @PostMapping("/v1/form-requests")
    @Operation(summary = "Send a request: {formId, values: {fieldKey: value}}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submit(@RequestBody Map<String, Object> body) {
        return ok(requests.submit(body));
    }

    @GetMapping("/v1/form-requests/mine")
    @Operation(summary = "Requests I sent, newest first")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> mine() {
        return ok(requests.mine());
    }

    @PostMapping("/v1/form-requests/{id}/cancel")
    @Operation(summary = "Cancel my request while it is open")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancel(@PathVariable Long id) {
        return ok(requests.cancel(id));
    }

    @GetMapping("/v1/form-requests/review")
    @Operation(summary = "Requests I approve (HR: the whole company); status OPEN | DONE | APPROVED | REJECTED | CANCELLED | ALL")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> review(@RequestParam(required = false) String status,
                                                                         @RequestParam(required = false) Long formId) {
        return ok(requests.review(status, formId));
    }

    @GetMapping("/v1/form-requests/{id}")
    @Operation(summary = "One request (the sender, its approvers, or HR)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable Long id) {
        return ok(requests.detail(id));
    }

    @PostMapping("/v1/form-requests/{id}/decide")
    @Operation(summary = "Approve or reject: {decision: APPROVED | REJECTED, comment}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> decide(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(requests.decide(id, str(body.get("decision")), str(body.get("comment"))));
    }

    @PostMapping("/v1/form-requests/decide")
    @Operation(summary = "The same decision on several requests: {ids, decision, comment}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> decideMany(@RequestBody Map<String, Object> body) {
        List<Long> ids = body.get("ids") instanceof List<?> l
                ? l.stream().filter(o -> o instanceof Number).map(o -> ((Number) o).longValue()).toList() : List.of();
        return ok(requests.decideMany(ids, str(body.get("decision")), str(body.get("comment"))));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", payload, LocalDateTime.now()));
    }
}
