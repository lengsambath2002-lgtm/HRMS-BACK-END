package com.lsb.hrms.platform.controller;

import com.lsb.hrms.auth.service.SignupService;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.platform.service.CompanyService;
import com.lsb.hrms.auth.service.LocalAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.lsb.hrms.platform.service.PlatformActivityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Company sign-up (public), the signed-in user's company, and organization management for
 * platform admins.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Company / Organization management")
public class CompanyController {

    private final CompanyService companyService;
    private final SignupService signupService;
    private final PlatformActivityService platformActivityService;
    private final com.lsb.hrms.platform.service.CompanyExportService companyExportService;

    // ------------------------------------------------------------ public sign-up

    @PostMapping("/v1/company/send-code")
    @Operation(summary = "Company sign-up step 1: email a verification code to the admin")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendCode(@RequestBody Map<String, String> body) {
        return ok("Verification code sent.", companyService.sendSignupCode(body.get("eml"), body.get("flnm")));
    }

    @PostMapping("/v1/company/register")
    @Operation(summary = "Company sign-up step 2: create the company and its HR admin (pending approval)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> register(@RequestBody Map<String, String> body) {
        return ok("Company registered. It is waiting for approval.", companyService.registerCompany(body));
    }

    @GetMapping("/v1/company/code/{code}")
    @Operation(summary = "Employee sign-up: company name and departments for a company code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> byCode(@PathVariable String code) {
        return ok("OK", signupService.companyByCode(code));
    }

    // ------------------------------------------------------------ own company

    @GetMapping("/v1/company/me")
    @Operation(summary = "The signed-in user's company, including the code to share with employees")
    public ResponseEntity<ApiResponse<Map<String, Object>>> myCompany() {
        return ok("OK", companyService.myCompany());
    }

    // ------------------------------------------------- platform: organizations

    @GetMapping("/platform/companies")
    @Operation(summary = "List companies (optional status: PENDING, ACTIVE, SUSPENDED, REJECTED). "
            + "With page (from 0): one page {content, pagination}, optional q (name, code or email) and size (max 100).")
    public ResponseEntity<? extends ApiResponse<?>> list(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String q,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(defaultValue = "20") int size) {
        if (page == null) return ok("OK", companyService.listCompanies(status));
        return ok("OK", companyService.searchCompanies(status, q, page, size));
    }

    @GetMapping("/platform/companies/stats")
    @Operation(summary = "Company counts by status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> stats() {
        return ok("OK", companyService.companyStats());
    }

    @GetMapping("/platform/companies/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable String id) {
        return ok("OK", companyService.companyDetail(id));
    }

    @PutMapping("/platform/companies/{id}")
    @Operation(summary = "Edit company name, code or contact details")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable String id, @RequestBody Map<String, Object> body) {
        return ok("Company updated.", companyService.updateCompany(id, body));
    }

    @PostMapping("/platform/companies/{id}/approve")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approve(@PathVariable String id) {
        return ok("Company approved.", companyService.approveCompany(id));
    }

    @PostMapping("/platform/companies/{id}/reject")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reject(@PathVariable String id, @RequestBody(required = false) Map<String, String> body) {
        return ok("Company rejected.", companyService.rejectCompany(id, body == null ? null : body.get("reason")));
    }

    @PostMapping("/platform/companies/{id}/suspend")
    public ResponseEntity<ApiResponse<Map<String, Object>>> suspend(@PathVariable String id, @RequestBody(required = false) Map<String, String> body) {
        return ok("Company suspended.", companyService.suspendCompany(id, body == null ? null : body.get("reason")));
    }

    @PostMapping("/platform/companies/{id}/reactivate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reactivate(@PathVariable String id) {
        return ok("Company reactivated.", companyService.reactivateCompany(id));
    }

    @PutMapping("/platform/companies/{id}/plan")
    @Operation(summary = "Set the plan: plan (TRIAL, STARTER, STANDARD, ENTERPRISE), employeeLimit (empty = none), trialEndsAt, reason")
    public ResponseEntity<ApiResponse<Map<String, Object>>> plan(@PathVariable String id, @RequestBody Map<String, Object> body) {
        return ok("Plan updated.", companyService.updatePlan(id, body));
    }

    @PostMapping("/platform/companies/{id}/close")
    @Operation(summary = "Close a company: nobody can sign in; data kept for the retention period, then anonymised")
    public ResponseEntity<ApiResponse<Map<String, Object>>> close(@PathVariable String id, @RequestBody(required = false) Map<String, String> body) {
        return ok("Company closed.", companyService.closeCompany(id, body == null ? null : body.get("reason")));
    }

    @PostMapping("/platform/companies/{id}/reopen")
    @Operation(summary = "Reopen a closed company while its data is still kept")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reopen(@PathVariable String id) {
        return ok("Company reopened.", companyService.reopenCompany(id));
    }

    @GetMapping("/platform/companies/{id}/export")
    @Operation(summary = "Download a copy of the company's data (ZIP of CSV files)")
    public ResponseEntity<byte[]> export(@PathVariable String id) {
        byte[] zip = companyExportService.export(id);
        String name = "company-" + id.replaceAll("[^A-Za-z0-9_-]", "") + "-" + java.time.LocalDate.now() + ".zip";
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("application/zip"))
                .body(zip);
    }

    @GetMapping("/platform/activity")
    @Operation(summary = "What platform admins did, newest first (optional orgId for one company)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> activity(@RequestParam(required = false) String orgId,
                                                                          @RequestParam(defaultValue = "100") int limit) {
        return ok("OK", platformActivityService.list(orgId, limit));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
