package com.kosign.bizweb_lms.employee.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Self-service profile (any signed-in employee) and HR's review of profile changes. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Profile")
public class ProfileController {

    private final ProfileService profiles;

    @GetMapping("/v1/me/profile")
    @Operation(summary = "My profile, which details I can change, and my change requests")
    public ResponseEntity<ApiResponse<Map<String, Object>>> mine() {
        return ok("OK", profiles.myProfile());
    }

    @PatchMapping("/v1/me/profile/contact")
    @Operation(summary = "Change my contact details (phone, address, emergency contact, photo)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> contact(@RequestBody Map<String, String> body) {
        return ok("Saved.", profiles.updateContact(body));
    }

    @PostMapping("/v1/me/profile/changes")
    @Operation(summary = "Ask HR to change personal details",
            description = "Body: {\"fields\": {\"fullName\": \"...\"}, \"note\": \"why\"}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> request(@RequestBody ChangeBody body) {
        return ok("Sent to HR.", profiles.requestChanges(body.fields(), body.note()));
    }

    @PostMapping("/v1/me/profile/changes/{id}/withdraw")
    @Operation(summary = "Withdraw my change request while HR has not decided")
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdraw(@PathVariable Long id) {
        return ok("Withdrawn.", profiles.withdraw(id));
    }

    @GetMapping("/admin/profile-changes")
    @Operation(summary = "Profile change requests of my company (HR)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list(@RequestParam(required = false) String status) {
        return ok("OK", profiles.companyRequests(status));
    }

    @GetMapping("/admin/profile-changes/pending-count")
    @Operation(summary = "How many profile changes wait for HR")
    public ResponseEntity<ApiResponse<Long>> pending() {
        return ok("OK", profiles.pendingCount());
    }

    @PostMapping("/admin/profile-changes/{id}/approve")
    @Operation(summary = "Approve a profile change: the new value is applied")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approve(@PathVariable Long id,
                                                                    @RequestBody(required = false) DecisionBody body) {
        return ok("Approved.", profiles.decide(id, true, body == null ? null : body.note()));
    }

    @PostMapping("/admin/profile-changes/{id}/reject")
    @Operation(summary = "Reject a profile change (a reason is required)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reject(@PathVariable Long id,
                                                                   @RequestBody DecisionBody body) {
        return ok("Rejected.", profiles.decide(id, false, body == null ? null : body.note()));
    }

    public record ChangeBody(Map<String, String> fields, String note) {}

    public record DecisionBody(String note) {}

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
