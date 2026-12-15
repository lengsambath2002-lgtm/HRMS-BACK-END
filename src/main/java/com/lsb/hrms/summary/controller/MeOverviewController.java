package com.lsb.hrms.summary.controller;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.summary.service.MeOverviewService;
import com.lsb.hrms.summary.service.MeOverviewService.BadgeRanges;
import com.lsb.hrms.summary.service.MeOverviewService.HomeParams;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Merged reads for the signed-in user ("one call instead of many"). Contracts:
 * docs/api-merge-2026-12.md. A part the caller may not see, or that fails, is null; the call itself
 * does not fail because of one part.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Me (merged reads)")
public class MeOverviewController {

    private final MeOverviewService service;

    @GetMapping("/v1/me/badge-counts")
    @Operation(summary = "All sidebar badge numbers in one call",
            description = "{pendingSignups, lockedAccounts, pendingProfileChanges} for HR admins (null otherwise); "
                    + "{pendingLeave, pendingOvertime} = total_count of /team/leave-requests and /team/overtime-requests "
                    + "(null when the caller may not open them). Optional ranges default to the sidebar's: leave one month "
                    + "back to one month ahead, overtime one month back to today.")
    public ResponseEntity<ApiResponse<Map<String, Long>>> badgeCounts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate leaveStartDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate leaveEndDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate overtimeStartDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate overtimeEndDate) {
        return ok(service.badgeCounts(new BadgeRanges(leaveStartDate, leaveEndDate, overtimeStartDate, overtimeEndDate)));
    }

    @GetMapping("/v1/me/bootstrap")
    @Operation(summary = "What the app shell loads on every page, in one call",
            description = "{session, user, access, branding, approvers, checkinToday, badges}: each is the payload of "
                    + "/v1/session, /summary/logInUser, /v1/me/access, /v1/company/branding, "
                    + "/summary/getManagerApprover?requestType=LEAVE, /v1/checkin/me and /v1/me/badge-counts.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bootstrap(
            HttpServletRequest request,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate leaveStartDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate leaveEndDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate overtimeStartDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate overtimeEndDate) {
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        return ok(service.bootstrap(token, new BadgeRanges(leaveStartDate, leaveEndDate, overtimeStartDate, overtimeEndDate)));
    }

    @GetMapping("/v1/me/home")
    @Operation(summary = "The dashboard's data in one call",
            description = "{summary, overtimeBalance, penalty, checkinToday, announcements, teamLeave}. year: summary and "
                    + "penalty year (default this year); month + monthYear: overtime balance month (default this month, "
                    + "monthYear defaults to year); from/to: team leave range (default today); penaltyFrom/penaltyTo "
                    + "default to the whole year.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> home(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer monthYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "dvsn_CD", required = false) String dvsnCd,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate penaltyFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate penaltyTo) {
        if (month != null && (month < 1 || month > 12)) {
            throw new IllegalArgumentException("month must be 1-12");
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("\"to\" must not be before \"from\"");
        }
        return ok(service.home(new HomeParams(year, month, monthYear, from, to, dvsnCd, penaltyFrom, penaltyTo)));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", payload, LocalDateTime.now()));
    }
}
