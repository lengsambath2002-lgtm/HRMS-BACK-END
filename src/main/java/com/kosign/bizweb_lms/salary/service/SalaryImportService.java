package com.kosign.bizweb_lms.salary.service;

import com.kosign.bizweb_lms.schedule.service.MonthWorkingDaysService;

import com.kosign.bizweb_lms.salary.dto.SalaryImportResultDto;
import com.kosign.bizweb_lms.salary.dto.SalaryImportValidationDto;
import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import com.kosign.bizweb_lms.overtime.repository.OverTimeRequestRepository;
import com.kosign.bizweb_lms.calendar.repository.PublicHolidayRespository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SalaryImportService {

    private final UserRepository userRepository;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final MonthWorkingDaysService monthWorkingDaysService;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;

    /**
     * Generate Excel template for salary import.
     * Columns: InternalId, Full Name, salary.
     * InternalId and Full Name are pre-filled from active users; salary is left for admin input.
     * @return Excel file bytes (.xlsx)
     */
    public byte[] generateSalaryImportTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Salary Import");

            // Header
            Row headerRow = sheet.createRow(0);
            String[] headers = {"InternalId", "Full Name", "salary"};
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
            }

            // Data rows: active users (internalId + full name), salary empty
            int rowNum = 1;
            // Only the importing HR's own company.
            List<User> users = currentCompany.filterOwn(userRepository.findAllUser());
            for (User user : users) {
                Row row = sheet.createRow(rowNum++);
                String internalId = user.getInternalId() != null ? user.getInternalId() : "";
                String fullName = user.getFullName() != null ? user.getFullName() : user.getName();

                row.createCell(0).setCellValue(internalId);
                row.createCell(1).setCellValue(fullName != null ? fullName : "");
                row.createCell(2).setCellValue(""); // salary left for admin to input
            }

            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                workbook.write(out);
                return out.toByteArray();
            }
        }
    }

    /**
     * Generate Excel file of monthly overtime with calculations from import result.
     * Only includes employees that have overtime (validations already filtered).
     */
    public byte[] generateOvertimeExportExcel(List<SalaryImportValidationDto> validations) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Monthly Overtime");
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                    "Row", "Internal ID", "LoginId", "Employee Name", "Team",
                    "Overtime Date", "Start Time", "End Time", "Total Hours", "Calc Total Hours",
                    "Basic Salary", "Overtime Fee", "Meal Fee", "Total Fee", "Objective", "Day of Week", "Holiday"
            };
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
            }
            int rowNum = 1;
            for (SalaryImportValidationDto dto : validations) {
                Row row = sheet.createRow(rowNum++);
                setCell(row, 0, dto.getRowNumber());
                setCell(row, 1, dto.getInternalId());
                setCell(row, 2, dto.getEmployeeId());
                setCell(row, 3, dto.getEmployeeName());
                setCell(row, 4, dto.getTeam());
                setCell(row, 5, dto.getOvertimeDate() != null ? dto.getOvertimeDate().toString() : "");
                setCell(row, 6, dto.getStartTime() != null ? dto.getStartTime().toString() : "");
                setCell(row, 7, dto.getEndTime() != null ? dto.getEndTime().toString() : "");
                setCell(row, 8, dto.getTotalHours());
                setCell(row, 9, dto.getCalTotalHours());
                setCell(row, 10, dto.getBasicSalary() != null ? dto.getBasicSalary().doubleValue() : null);
                setCell(row, 11, dto.getOvertimeFee());
                setCell(row, 12, dto.getMealFee());
                setCell(row, 13, dto.getTotalFee());
                setCell(row, 14, dto.getObjective());
                setCell(row, 15, dto.getDayOfWeek());
                setCell(row, 16, dto.getHoliday());
            }
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                workbook.write(out);
                return out.toByteArray();
            }
        }
    }

    private void setCell(Row row, int col, Object value) {
        Cell cell = row.createCell(col);
        if (value == null) {
            cell.setCellValue("");
        } else if (value instanceof Number) {
            cell.setCellValue(((Number) value).doubleValue());
        } else {
            cell.setCellValue(value.toString());
        }
    }

    /**
     * Process salary import file without storing salary data
     * Validates employee data and returns overtime records for each employee
     * @param file Excel or CSV file with columns: InternalId, Full Name, salary
     * @param startDate Start date for overtime calculation period
     * @param endDate End date for overtime calculation period
     */
    public SalaryImportResultDto processSalaryImport(MultipartFile file, LocalDate startDate, LocalDate endDate) throws IOException {
        return processSalaryImport(file, startDate, endDate, null, null);
    }

    /**
     * Process salary import file without storing salary data.
     * Uses a single salary month (year+month) to resolve configured month working days.
     *
     * If salaryYear/salaryMonth are null, defaults to endDate's year/month.
     */
    public SalaryImportResultDto processSalaryImport(
            MultipartFile file,
            LocalDate startDate,
            LocalDate endDate,
            Integer salaryYear,
            Integer salaryMonth) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty or not provided");
        }

        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Start date and end date are required");
        }

        if (!endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("End date must be after start date");
        }

        int resolvedSalaryYear = (salaryYear != null) ? salaryYear : endDate.getYear();
        int resolvedSalaryMonth = (salaryMonth != null) ? salaryMonth : endDate.getMonthValue();
        if (resolvedSalaryMonth < 1 || resolvedSalaryMonth > 12) {
            throw new IllegalArgumentException("salaryMonth must be between 1 and 12");
        }
        int workingDaysPerMonth = monthWorkingDaysService.getWorkingDaysForMonth(resolvedSalaryYear, resolvedSalaryMonth);

        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.endsWith(".xlsx") && !filename.endsWith(".xls") && !filename.endsWith(".csv"))) {
            throw new IllegalArgumentException("Invalid file format. Only Excel (.xlsx, .xls) and CSV files are supported.");
        }

        // Rows are matched only against employees of the importing HR's company.
        Map<String, User> ownEmployees = new HashMap<>();
        for (User u : currentCompany.ownUsers()) {
            if (u.getInternalId() != null && !u.getInternalId().isBlank()) {
                ownEmployees.putIfAbsent(u.getInternalId().trim(), u);
            }
        }

        List<SalaryImportValidationDto> validations = new ArrayList<>();
        int totalRecords = 0;
        int successfulRecords = 0;
        int failedRecords = 0;

        log.info("Starting salary import processing. Date range: {} to {} (salaryMonth={}, workingDaysPerMonth={})",
                startDate, endDate, resolvedSalaryYear + "-" + String.format("%02d", resolvedSalaryMonth), workingDaysPerMonth);
        
        try (InputStream inputStream = file.getInputStream()) {
            if (filename.endsWith(".csv")) {
                processCsvFile(inputStream, validations, startDate, endDate, workingDaysPerMonth, ownEmployees);
            } else {
                processExcelFile(inputStream, validations, startDate, endDate, workingDaysPerMonth, ownEmployees);
            }

            totalRecords = validations.size();
            // Count records:
            // - Records with overtimeDate (individual overtime entries) = successful
            // - Records without overtimeDate but with overtimeFee > 0 (summary rows) = successful (part of employee group)
            // - Records without overtimeDate and overtimeFee = 0 (employees with no overtime) = not counted as failed, just informational
            long recordsWithOvertime = validations.stream()
                    .filter(v -> v.getOvertimeDate() != null)
                    .count();
            long summaryRows = validations.stream()
                    .filter(v -> v.getOvertimeDate() == null && v.getOvertimeFee() != null && v.getOvertimeFee() > 0)
                    .count();
            long employeesWithoutOvertime = validations.stream()
                    .filter(v -> v.getOvertimeDate() == null && (v.getOvertimeFee() == null || v.getOvertimeFee() == 0))
                    .count();
            
            // Successful = employees with overtime entries (individual entries + summary rows)
            successfulRecords = (int) (recordsWithOvertime + summaryRows);
            // Failed = employees without overtime (informational, not really "failed")
            failedRecords = (int) employeesWithoutOvertime;
            
            log.info("Salary import processing completed. Total records: {} ({} overtime entries, {} summary rows, {} employees without overtime)", 
                    totalRecords, recordsWithOvertime, summaryRows, employeesWithoutOvertime);
        } catch (Exception e) {
            log.error("Error processing salary import file", e);
            throw new IOException("Failed to process file: " + e.getMessage(), e);
        }

        String message = String.format(
            "Processed %d overtime records. %d successful, %d failed. Note: Salary data is not stored as per HR policy.",
            totalRecords, successfulRecords, failedRecords
        );

        return SalaryImportResultDto.builder()
                .totalRecords(totalRecords)
                .successfulRecords(successfulRecords)
                .failedRecords(failedRecords)
                .validations(validations)
                .message(message)
                .build();
    }

    private void processExcelFile(InputStream inputStream, List<SalaryImportValidationDto> validations, 
                                   LocalDate startDate, LocalDate endDate, int workingDaysPerMonth, Map<String, User> ownEmployees) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rowIterator = sheet.iterator();

            // Skip header row
            if (rowIterator.hasNext()) {
                rowIterator.next();
            }

            int rowNumber = 2; // Start from row 2 (1-indexed, accounting for header)
            int processedRows = 0;
            while (rowIterator.hasNext()) {
                Row row = rowIterator.next();
                // Skip empty rows
                if (isRowEmpty(row)) {
                    rowNumber++;
                    continue;
                }
                processEmployeeRow(row, rowNumber, startDate, endDate, workingDaysPerMonth, validations, ownEmployees);
                processedRows++;
                rowNumber++;
            }
            log.info("Processed {} rows from Excel file", processedRows);
        }
    }
    
    private boolean isRowEmpty(Row row) {
        if (row == null) {
            return true;
        }
        for (int i = 0; i < row.getLastCellNum(); i++) {
            Cell cell = row.getCell(i);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String cellValue = getCellValueAsString(cell);
                if (cellValue != null && !cellValue.trim().isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private void processCsvFile(InputStream inputStream, List<SalaryImportValidationDto> validations,
                                 LocalDate startDate, LocalDate endDate, int workingDaysPerMonth, Map<String, User> ownEmployees) throws IOException {
        // For CSV, we'll use a simple parser
        // In production, consider using Apache Commons CSV or OpenCSV
        String content = new String(inputStream.readAllBytes());
        String[] lines = content.split("\n");

        if (lines.length < 2) {
            throw new IllegalArgumentException("CSV file must have at least a header row and one data row");
        }

        // Skip header (line 0)
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] values = parseCsvLine(line);
            processEmployeeCsvRow(values, i + 1, startDate, endDate, workingDaysPerMonth, validations, ownEmployees);
        }
    }

    private String[] parseCsvLine(String line) {
        List<String> values = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder currentValue = new StringBuilder();

        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                values.add(currentValue.toString().trim());
                currentValue = new StringBuilder();
            } else {
                currentValue.append(c);
            }
        }
        values.add(currentValue.toString().trim());
        return values.toArray(new String[0]);
    }

    private void processEmployeeRow(Row row, int rowNumber, LocalDate startDate, LocalDate endDate, int workingDaysPerMonth,
                                     List<SalaryImportValidationDto> validations, Map<String, User> ownEmployees) {
        try {
            // Expected columns: InternalId, Full Name, salary
            String employeeId = getCellValueAsString(row.getCell(0));
            String employeeName = getCellValueAsString(row.getCell(1));
            String salaryStr = getCellValueAsString(row.getCell(2));

            // Skip if employee ID is empty
            if (employeeId == null || employeeId.trim().isEmpty()) {
                log.debug("Skipping row {} - empty employee ID", rowNumber);
                return;
            }

            log.debug("Processing row {}: employeeId={}, employeeName={}, salary={}", 
                    rowNumber, employeeId, employeeName, salaryStr);
            
            processEmployeeData(employeeId, employeeName, salaryStr, startDate, endDate, workingDaysPerMonth, rowNumber, validations, ownEmployees);
        } catch (Exception e) {
            log.error("Error processing row {}: {}", rowNumber, e.getMessage(), e);
            // Don't add error records - only add successful overtime entries
        }
    }

    private void processEmployeeCsvRow(String[] values, int rowNumber, LocalDate startDate, LocalDate endDate,
                                       int workingDaysPerMonth,
                                       List<SalaryImportValidationDto> validations, Map<String, User> ownEmployees) {
        try {
            if (values.length < 3) {
                validations.add(SalaryImportValidationDto.builder()
                        .rowNumber(rowNumber)
                        .employeeId(values.length > 0 ? values[0] : "")
                        .employeeName(values.length > 1 ? values[1] : "")
                        .build());
                return;
            }

            String employeeId = values[0];
            String employeeName = values[1];
            String salaryStr = values[2];

            processEmployeeData(employeeId, employeeName, salaryStr, startDate, endDate, workingDaysPerMonth, rowNumber, validations, ownEmployees);
        } catch (Exception e) {
            log.error("Error processing CSV row {}: {}", rowNumber, e.getMessage());
            validations.add(SalaryImportValidationDto.builder()
                    .rowNumber(rowNumber)
                    .employeeId(values.length > 0 ? values[0] : "")
                    .employeeName(values.length > 1 ? values[1] : "")
                    .build());
        }
    }

    private void processEmployeeData(
            String employeeId, String employeeName, String salaryStr,
            LocalDate startDate, LocalDate endDate, int workingDaysPerMonth, int rowNumber,
            List<SalaryImportValidationDto> validations, Map<String, User> ownEmployees) {

        // Validate employee ID (internalId from base file)
        if (employeeId == null || employeeId.trim().isEmpty()) {
            log.debug("Skipping row {} - employee ID is empty", rowNumber);
            return;
        }

        // Find employee by internalId only (base comparison uses internalId)
        Optional<User> userOpt = Optional.ofNullable(ownEmployees.get(employeeId.trim()));
        
        if (userOpt.isEmpty()) {
            log.warn("Employee not found in your company: {} (row {})", employeeId, rowNumber);
            return;
        }

        User user = userOpt.get();

        // Validate and parse salary (handle $ prefix)
        BigDecimal baseSalary;
        try {
            // Remove $ sign and any whitespace
            String cleanedSalary = salaryStr.trim().replace("$", "").replace(",", "").trim();
            if (cleanedSalary.isEmpty()) {
                log.warn("Empty salary for employee {} (row {})", employeeId, rowNumber);
                return;
            }
            
            baseSalary = new BigDecimal(cleanedSalary);
            if (baseSalary.compareTo(BigDecimal.ZERO) <= 0) {
                log.warn("Invalid salary (<= 0) for employee {} (row {}): {}", employeeId, rowNumber, baseSalary);
                return;
            }
        } catch (NumberFormatException e) {
            log.warn("Invalid salary format for employee {} (row {}): {}", employeeId, rowNumber, salaryStr);
            return;
        }

        // Get ALL overtime records for the period (any status) for debugging
        List<Overtime> overtimeRecords = overTimeRequestRepository.findAllByUserAndRequestDateBetween(
                user, startDate, endDate);

        log.info("=== OVERTIME QUERY RESULT ===");
        log.info("Employee: {} (internalId from base: {}, userId: {})", user.getFullName(), employeeId, user.getId());
        log.info("Date range: {} to {}", startDate, endDate);
        log.info("Total overtime records found: {}", overtimeRecords.size());

        // Log status breakdown for debugging
        if (!overtimeRecords.isEmpty()) {
            long pendingCount = overtimeRecords.stream().filter(ot -> ot.getStatus() == OverTimeStatus.PENDING).count();
            long approvedCount = overtimeRecords.stream().filter(ot -> ot.getStatus() == OverTimeStatus.ACCEPTED).count();
            long rejectedCount = overtimeRecords.stream().filter(ot -> ot.getStatus() == OverTimeStatus.REJECTED).count();
            log.info("Status breakdown: PENDING={}, APPROVED={}, REJECTED={}", 
                    pendingCount, approvedCount, rejectedCount);
            
            // Log details of each record for debugging
            for (Overtime ot : overtimeRecords) {
                log.info("  - Overtime ID: {}, Date: {}, Status: {}, Start: {}, End: {}", 
                        ot.getId(), ot.getOvertimeDate(), ot.getStatus(), ot.getStartTime(), ot.getEndTime());
            }
        } else {
            // If no records found, check if there are ANY overtime records for this user at all
            List<Overtime> allUserOvertime = overTimeRequestRepository.findByUser(user);
            log.info("No overtime records in date range. Total overtime records for this user (all time): {}", allUserOvertime.size());
            if (!allUserOvertime.isEmpty()) {
                log.info("Sample overtime dates for this user: {}", 
                        allUserOvertime.stream()
                                .limit(5)
                                .map(ot -> ot.getOvertimeDate().toString() + " (" + ot.getStatus() + ")")
                                .toList());
            }
        }
        log.info("=============================");

        // Filter only approved overtime
        List<Overtime> approvedOvertime = overtimeRecords.stream()
                .filter(ot -> ot.getStatus() == OverTimeStatus.ACCEPTED)
                .toList();

        log.info("Found {} approved overtime records for employee {} (internalId: {})",
                approvedOvertime.size(), user.getFullName(), employeeId);

        // If no approved overtime, do not include this employee (don't show employees with no OT)
        if (approvedOvertime.isEmpty()) {
            log.info("No approved overtime for employee {} - skipping from result", employeeId);
            return;
        }

        // Get user's job type (working days resolved per overtime date in createOvertimeRecord)
        String jobType = user.getJobType();

        // Create one row per overtime entry
        int recordNumber = 1;
        List<SalaryImportValidationDto> employeeRecords = new ArrayList<>();
        for (Overtime overtime : approvedOvertime) {
            try {
                SalaryImportValidationDto dto = createOvertimeRecord(
                        overtime, baseSalary, workingDaysPerMonth, jobType, rowNumber, recordNumber, user);
                employeeRecords.add(dto);
                recordNumber++;
            } catch (IllegalArgumentException e) {
                log.error("Skipping invalid overtime record {} for employee {}: {}", 
                        overtime.getId(), employeeId, e.getMessage());
                // Skip this record and continue with next one
            }
        }
        
        // Add all individual records
        validations.addAll(employeeRecords);
        
        // Add summary row for this employee
        if (!employeeRecords.isEmpty()) {
            SalaryImportValidationDto summaryRow = createSummaryRow(employeeRecords, rowNumber, user);
            validations.add(summaryRow);
        }
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) {
            return "";
        }

        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getDateCellValue().toString();
                } else {
                    // Format numeric value without decimal if it's a whole number
                    double numericValue = cell.getNumericCellValue();
                    if (numericValue == (long) numericValue) {
                        return String.valueOf((long) numericValue);
                    } else {
                        return String.valueOf(numericValue);
                    }
                }
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                return cell.getCellFormula();
            default:
                return "";
        }
    }

    /**
     * Create an overtime record DTO for the response
     */
    private SalaryImportValidationDto createOvertimeRecord(
            Overtime overtime, BigDecimal baseSalary, int workingDaysPerMonth, String jobType,
            int rowNumber, int recordNumber, User user) {
        
        LocalDate otDate = overtime.getOvertimeDate();
        LocalTime startTime = overtime.getStartTime();
        LocalTime endTime = overtime.getEndTime();
        
        // Validate required fields
        if (otDate == null) {
            log.warn("Overtime record {} has null overtimeDate, skipping", overtime.getId());
            throw new IllegalArgumentException("Overtime date cannot be null");
        }
        if (startTime == null || endTime == null) {
            log.warn("Overtime record {} has null startTime or endTime (start: {}, end: {}), skipping", 
                    overtime.getId(), startTime, endTime);
            throw new IllegalArgumentException("Overtime start time and end time cannot be null");
        }
        
        // Calculate total hours from startTime to endTime
        Duration duration = Duration.between(startTime, endTime);
        if (duration.isNegative() || duration.isZero()) {
            // Handle next-day scenario
            duration = duration.plusDays(1);
        }
        double totalHours = duration.toMinutes() / 60.0;
        
        // Check if it's a weekend or holiday
        boolean isWeekend = isWeekend(otDate);
        String orgId = com.kosign.bizweb_lms.common.tenant.CompanySettings.orgOf(user);
        boolean isHoliday = isHoliday(orgId, otDate);
        String holidayName = getHolidayName(orgId, otDate);
        
        // Determine day of week
        String dayOfWeek = (isHoliday || isWeekend) ? "Holiday" : "Weekday";
        
        // Calculate Calc. Total Hours: For weekdays, cap at 2.00 (or 3.00 if reason starts with "**")
        // For holidays/weekends, use actual hours
        double calcTotalHours = totalHours;
        if (!isHoliday && !isWeekend) {
            // Weekday: cap at 2.00 hours normally, or 3.00 if reason starts with "**"
            String reason = overtime.getReason() != null ? overtime.getReason() : "";
            if (reason.startsWith("**")) {
                // Can calculate up to 3 hours if reason starts with "**"
                calcTotalHours = Math.min(totalHours, 3.0);
            } else {
                // Normal weekday: cap at 2.00 hours
                calcTotalHours = Math.min(totalHours, 2.0);
            }
        }
        
        // Calculate overtime fee
        BigDecimal overtimeFee = calculateOvertimeFee(
                overtime, baseSalary, workingDaysPerMonth, jobType, calcTotalHours, isHoliday, isWeekend);
        
        // Calculate meal fee (considering 1-hour lunch break for weekend/holiday)
        BigDecimal mealFee = calculateMealFeeForRecord(orgId, totalHours, isHoliday, isWeekend, otDate);
        
        // Total fee = overtime fee + meal fee
        BigDecimal totalFee = overtimeFee.add(mealFee);
        
        // Get team (if available from user)
        String team = user.getDepartment() != null ? user.getDepartment().getName() : "";
        
        return SalaryImportValidationDto.builder()
                .rowNumber(rowNumber)
                .internalId(user.getInternalId() != null ? user.getInternalId() : "")
                .employeeId(user.getLoginId())
                .employeeName(user.getFullName() != null ? user.getFullName() : user.getName())
                .team(team)
                .overtimeDate(otDate)
                .startTime(startTime)
                .endTime(endTime)
                .totalHours(roundToTwoDecimals(totalHours))
                .calTotalHours(roundToTwoDecimals(calcTotalHours))
                .basicSalary(baseSalary)
                .overtimeFee(overtimeFee.doubleValue())
                .mealFee(mealFee.doubleValue())
                .totalFee(totalFee.doubleValue())
                .objective(overtime.getReason() != null ? overtime.getReason() : "")
                .dayOfWeek(dayOfWeek)
                .holiday(holidayName)
                .build();
    }
    
    /**
     * Get holiday name for a given date
     */
    private String getHolidayName(String orgId, LocalDate date) {
        List<Public_Holiday> holidays = publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId);
        String formattedDate = date.toString();
        return holidays.stream()
                .filter(holiday -> holiday.getDate().equals(formattedDate))
                .map(Public_Holiday::getName)
                .findFirst()
                .orElse("");
    }
    
    /**
     * Calculate overtime fee for a record
     * Uses standard rounding (HALF_UP) on hours and final amount.
     */
    private BigDecimal calculateOvertimeFee(Overtime overtime, BigDecimal baseSalary,
                                             int workingDaysPerMonth, String jobType,
                                             double calcHours, boolean isHoliday, boolean isWeekend) {
        if (calcHours <= 0) {
            return BigDecimal.ZERO;
        }

        // Round calculated hours to 2 decimals first (normal rounding)
        BigDecimal hours = BigDecimal.valueOf(calcHours).setScale(2, RoundingMode.HALF_UP);

        BigDecimal hourlyRate = baseSalary
                .divide(BigDecimal.valueOf(workingDaysPerMonth), 4, RoundingMode.HALF_UP)
                .divide(BigDecimal.valueOf(8), 4, RoundingMode.HALF_UP);

        BigDecimal multiplier = (isHoliday || isWeekend)
                ? BigDecimal.valueOf(2.0)   // 200% for weekend/holiday
                : BigDecimal.valueOf(1.5);  // 150% for weekday

        return hourlyRate
                .multiply(hours)
                .multiply(multiplier)
                .setScale(2, RoundingMode.HALF_UP);
    }
    
    /**
     * Calculate meal fee for a record based on overtime policy
     * - Weekday: $2 from 1 hour up
     * - Weekend/Holiday: $2 for 5 hours or above (with 1-hour lunch break), $5 for special holidays
     */
    private BigDecimal calculateMealFeeForRecord(String orgId, double totalHours, boolean isHoliday, boolean isWeekend, LocalDate otDate) {
        if (isHoliday || isWeekend) {
            // Weekend/Holiday: Check for special holidays first
            if (isSpecialHoliday(orgId, otDate)) {
                // Special holidays (Khmer New Year, Pchum Ben, Water Festival): $5
                // Policy says: 5 hours or above OT includes meal support
                // With 1-hour lunch break, so check if totalHours >= 5
                if (totalHours >= 5.0) {
                    return BigDecimal.valueOf(5.00);
                }
                return BigDecimal.ZERO;
            } else {
                // Regular weekend/holiday: $2 for 5 hours or above (with 1-hour lunch break)
                // Policy: "5 hours or above OT includes meal support of $2 (Lunch break 1 hour)"
                // So we check if totalHours >= 5 (which means 4 hours work + 1 hour break)
                if (totalHours >= 5.0) {
                    return BigDecimal.valueOf(2.00);
                }
                return BigDecimal.ZERO;
            }
        } else {
            // Weekday: meal fee is $2 from 1 hour up
            if (totalHours >= 1.0) {
                return BigDecimal.valueOf(2.00);
            }
            return BigDecimal.ZERO;
        }
    }
    
    /**
     * Check if date is a special holiday (Khmer New Year, Pchum Ben, Water Festival)
     */
    private boolean isSpecialHoliday(String orgId, LocalDate date) {
        List<Public_Holiday> holidays = publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId);
        String formattedDate = date.toString();
        
        return holidays.stream()
                .filter(holiday -> holiday.getDate().equals(formattedDate))
                .anyMatch(holiday -> {
                    String name = holiday.getName().toLowerCase();
                    return name.contains("khmer new year") || 
                           name.contains("pchum ben") || 
                           name.contains("water festival");
                });
    }
    
    /**
     * Create a summary row for an employee's overtime entries
     */
    private SalaryImportValidationDto createSummaryRow(List<SalaryImportValidationDto> employeeRecords, 
                                                        int rowNumber, User user) {
        // Calculate totals
        double totalHours = employeeRecords.stream()
                .mapToDouble(r -> r.getTotalHours() != null ? r.getTotalHours() : 0.0)
                .sum();
        
        double calTotalHours = employeeRecords.stream()
                .mapToDouble(r -> r.getCalTotalHours() != null ? r.getCalTotalHours() : 0.0)
                .sum();
        
        double overtimeFee = employeeRecords.stream()
                .mapToDouble(r -> r.getOvertimeFee() != null ? r.getOvertimeFee() : 0.0)
                .sum();
        
        double mealFee = employeeRecords.stream()
                .mapToDouble(r -> r.getMealFee() != null ? r.getMealFee() : 0.0)
                .sum();
        
        double totalFee = employeeRecords.stream()
                .mapToDouble(r -> r.getTotalFee() != null ? r.getTotalFee() : 0.0)
                .sum();
        
        // Get basic salary and team from first record (all should have same basic salary and team)
        BigDecimal basicSalary = employeeRecords.get(0).getBasicSalary();
        String team = employeeRecords.get(0).getTeam() != null ? employeeRecords.get(0).getTeam() : "";
        
        return SalaryImportValidationDto.builder()
                .rowNumber(rowNumber)
                .internalId("")
                .employeeId("")
                .employeeName("")
                .team("") // Use team from employee records
                .overtimeDate(null) // Empty for summary row
                .startTime(null) // Empty for summary row
                .endTime(null) // Empty for summary row
                .totalHours(roundToTwoDecimals(totalHours))
                .calTotalHours(roundToTwoDecimals(calTotalHours))
                .basicSalary(basicSalary)
                .overtimeFee(roundToTwoDecimals(overtimeFee))
                .mealFee(roundToTwoDecimals(mealFee))
                .totalFee(roundToTwoDecimals(totalFee))
                .objective("") // Empty for summary row
                .dayOfWeek("") // Empty for summary row
                .holiday("") // Empty for summary row
                .build();
    }
    
    /**
     * Round to 2 decimal places
     */
    private Double roundToTwoDecimals(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }



    /**
     * Check if date is weekend
     */
    private boolean isWeekend(LocalDate date) {
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    /**
     * Check if date is holiday
     */
    private boolean isHoliday(String orgId, LocalDate date) {
        List<Public_Holiday> holidays = publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId);
        String formattedDate = date.toString();
        return holidays.stream().anyMatch(holiday -> holiday.getDate().equals(formattedDate));
    }
}

