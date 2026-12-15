package com.lsb.hrms.salary.controller;

import com.lsb.hrms.salary.dto.SalaryImportResultDto;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.salary.service.SalaryImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/admin/salary-import")
@RequiredArgsConstructor
@Tag(name = "Admin - Salary Import", description = "Admin APIs for importing employee salary data (data is not stored). Base comparison uses InternalId.")
public class AdminSalaryImportController {
    private final com.lsb.hrms.employee.service.RoleService roleService;

    private final SalaryImportService salaryImportService;

    /** Same per-file limit as POST /files/upload (app.upload.max-file-bytes, default 10 MB). */
    @org.springframework.beans.factory.annotation.Value("${app.upload.max-file-bytes:10485760}")
    private long maxFileBytes = 10_485_760L;

    @GetMapping("/download-template")
    @Operation(
            summary = "Download Excel template for salary import",
            description = "Returns an Excel (.xlsx) file with headers: LoginId, Full Name, salary. Use this template to fill in employee data for import."
    )
    public ResponseEntity<byte[]> downloadSalaryImportTemplate() {
        roleService.requirePermission("overtime.policy");
        try {
            byte[] excel = salaryImportService.generateSalaryImportTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers.setContentDispositionFormData("attachment", "salary_import_template.xlsx");
            headers.setContentLength(excel.length);
            return new ResponseEntity<>(excel, headers, HttpStatus.OK);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @Operation(
            summary = "Import monthly employee salary from file",
            description = "Uploads and processes an Excel or CSV file containing employee salary data. " +
                    "The file is validated but salary data is NOT stored in the database as per HR policy. " +
                    "Expected file format: InternalId, Full Name, salary (e.g., $400). " +
                    "Start date and end date must be provided to calculate overtime for the specified period. " +
                    "Returns validation results with overtime data for each row."
    )
    public ResponseEntity<ApiResponse<SalaryImportResultDto>> importSalaryFile(
            @Parameter(
                    description = "Excel (.xlsx, .xls) or CSV file containing employee salary data. Columns: InternalId, Full Name, salary",
                    required = true,
                    content = @Content(mediaType = "multipart/form-data", schema = @Schema(type = "string", format = "binary"))
            )
            @RequestPart(value = "file", required = true) MultipartFile file,
            @Parameter(description = "Start date for overtime calculation period in YYYY-MM-DD format (e.g., 2025-10-16)")
            @RequestParam(value = "startDate", required = true) String startDateStr,
            @Parameter(description = "End date for overtime calculation period in YYYY-MM-DD format (e.g., 2025-11-15)")
            @RequestParam(value = "endDate", required = true) String endDateStr) {
        roleService.requirePermission("overtime.policy");
        try {
            if (file == null || file.isEmpty()) {
                return ResponseEntity.badRequest().body(
                        ApiResponse.<SalaryImportResultDto>builder()
                                .status(false)
                                .statusCode(HttpStatus.BAD_REQUEST.value())
                                .message("File is required")
                                .payload(null)
                                .date(LocalDateTime.now())
                                .build()
                );
            }

            if (file.getSize() > maxFileBytes) {
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(
                        ApiResponse.<SalaryImportResultDto>builder()
                                .status(false)
                                .statusCode(HttpStatus.PAYLOAD_TOO_LARGE.value())
                                .message("File is too large. The limit is " + (maxFileBytes / (1024 * 1024)) + " MB.")
                                .payload(null)
                                .date(LocalDateTime.now())
                                .build()
                );
            }

            // Parse dates
            LocalDate startDate;
            LocalDate endDate;
            try {
                startDate = LocalDate.parse(startDateStr.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd"));
                endDate = LocalDate.parse(endDateStr.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            } catch (DateTimeParseException e) {
                return ResponseEntity.badRequest().body(
                        ApiResponse.<SalaryImportResultDto>builder()
                                .status(false)
                                .statusCode(HttpStatus.BAD_REQUEST.value())
                                .message("Invalid date format. Expected: YYYY-MM-DD (e.g., 2025-10-16)")
                                .payload(null)
                                .date(LocalDateTime.now())
                                .build()
                );
            }

            SalaryImportResultDto result = salaryImportService.processSalaryImport(file, startDate, endDate);

            return ResponseEntity.ok(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(true)
                            .statusCode(HttpStatus.OK.value())
                            .message(result.getMessage())
                            .payload(result)
                            .date(LocalDateTime.now())
                            .build()
            );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.BAD_REQUEST.value())
                            .message(e.getMessage())
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.INTERNAL_SERVER_ERROR.value())
                            .message("Failed to process file: " + e.getMessage())
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.INTERNAL_SERVER_ERROR.value())
                            .message("Unexpected error: " + e.getMessage())
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        }
    }

    @PostMapping(value = "/export-overtime", consumes = "multipart/form-data")
    @Operation(
            summary = "Export monthly overtime as Excel (with calculations)",
            description = "Uploads salary file and date range, then returns an Excel file of monthly overtime with calculations. " +
                    "Only employees who have approved overtime in the period are included (employees with no OT are not shown)."
    )
    public ResponseEntity<?> exportMonthlyOvertime(
            @RequestPart(value = "file", required = true) MultipartFile file,
            @RequestParam(value = "startDate", required = true) String startDateStr,
            @RequestParam(value = "endDate", required = true) String endDateStr) {
        roleService.requirePermission("overtime.policy");
        try {
            if (file == null || file.isEmpty()) {
                return ResponseEntity.badRequest().body(
                        ApiResponse.<SalaryImportResultDto>builder()
                                .status(false)
                                .statusCode(HttpStatus.BAD_REQUEST.value())
                                .message("File is required")
                                .payload(null)
                                .date(LocalDateTime.now())
                                .build()
                );
            }
            LocalDate startDate = LocalDate.parse(startDateStr.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            LocalDate endDate = LocalDate.parse(endDateStr.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            SalaryImportResultDto result = salaryImportService.processSalaryImport(file, startDate, endDate);
            byte[] excel = salaryImportService.generateOvertimeExportExcel(result.getValidations());
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            String filename = "monthly_overtime_" + startDate + "_" + endDate + ".xlsx";
            headers.setContentDispositionFormData("attachment", filename);
            headers.setContentLength(excel.length);
            return new ResponseEntity<>(excel, headers, HttpStatus.OK);
        } catch (DateTimeParseException e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.BAD_REQUEST.value())
                            .message("Invalid date format. Expected: YYYY-MM-DD")
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.BAD_REQUEST.value())
                            .message(e.getMessage())
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    ApiResponse.<SalaryImportResultDto>builder()
                            .status(false)
                            .statusCode(HttpStatus.INTERNAL_SERVER_ERROR.value())
                            .message("Failed to process file: " + e.getMessage())
                            .payload(null)
                            .date(LocalDateTime.now())
                            .build()
            );
        }
    }
}

