package com.lsb.hrms.platform.service;

import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.auth.service.AuthCurrentUser;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.leave.model.Leave;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.model.PlatformActivity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A copy of one company's data for the platform admin, as a ZIP of CSV files (company, units, employees,
 * leave requests, attendance), so a closing customer can be given their data. Every export is recorded.
 */
@Service
@RequiredArgsConstructor
public class CompanyExportService {

    private final AuthCurrentUser authCurrentUser;
    private final OrganizationRepository organizationRepository;
    private final PlatformActivityService activity;
    private final EntityManager em;

    @Transactional
    public byte[] export(String orgId) {
        if (authCurrentUser.currentPrincipal().isEmpty()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        }
        if (!authCurrentUser.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        }
        Organization company = organizationRepository.findById(orgId == null ? "" : orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
        if (company.getDataDeletedAt() != null) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "This company's personal data has already been deleted.");
        }
        String id = company.getId();
        List<Department> units = em.createQuery(
                "select d from Department d where d.organization.id = :o order by d.id", Department.class)
                .setParameter("o", id).getResultList();
        List<User> people = em.createQuery(
                "select u from User u where u.organization.id = :o order by u.id", User.class)
                .setParameter("o", id).getResultList();
        List<Leave> leaves = em.createQuery(
                "select l from Leave l where l.user.organization.id = :o order by l.id", Leave.class)
                .setParameter("o", id).getResultList();
        List<Attendance> days = em.createQuery(
                "select a from Attendance a where a.user.organization.id = :o order by a.date, a.id", Attendance.class)
                .setParameter("o", id).getResultList();

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            file(zip, "company.csv", List.of("id", "name", "code", "status", "contact_email", "contact_phone", "address",
                    "registered", "approved", "plan", "employee_limit", "trial_ends"),
                    List.of(company), o -> row(o.getId(), o.getName(), o.getCode(), o.isActive() ? "ACTIVE" : o.getStatus(),
                            o.getContactEmail(), o.getContactPhone(), o.getAddress(), o.getCreatedAt(), o.getApprovedAt(),
                            o.getPlan(), o.getEmployeeLimit(), o.getTrialEndsAt()));
            file(zip, "units.csv", List.of("id", "code", "name", "type", "parent_id", "head_employee_id", "active"),
                    units, d -> row(d.getId(), d.getDepartmentCode(), d.getName(), d.getUnitType(),
                            d.getParent() == null ? null : d.getParent().getId(), d.getHeadUserId(), d.getActive()));
            file(zip, "employees.csv", List.of("id", "login_id", "full_name", "khmer_name", "email", "phone", "gender",
                    "date_of_birth", "position", "unit", "hired", "active", "address", "emergency_contact", "emergency_phone"),
                    people, u -> row(u.getId(), u.getLoginId(), u.getFullName(), u.getKhmerName(), u.getEmail(), u.getPhone(),
                            u.getGender(), u.getDateOfBirth(), u.getPosition(),
                            u.getDepartment() == null ? null : u.getDepartment().getName(), u.getHiredDate(),
                            "N".equalsIgnoreCase(u.getActiveStatus()) ? "N" : "Y", u.getAddress(),
                            u.getEmergencyContactName(), u.getEmergencyContactPhone()));
            file(zip, "leave_requests.csv", List.of("id", "employee_login_id", "leave_type", "start", "end", "days",
                    "status", "reason", "applied", "approved", "rejected"),
                    leaves, l -> row(l.getId(), l.getUser() == null ? null : l.getUser().getLoginId(),
                            l.getLeaveType() == null ? null : l.getLeaveType().getName(), l.getStartDate(), l.getEndDate(),
                            l.getWorkDayFraction(), l.getStatus(), l.getReason(), l.getAppliedDate(), l.getApprovedDate(),
                            l.getRejectedDate()));
            file(zip, "attendance.csv", List.of("employee_login_id", "date", "scans"),
                    days, a -> row(a.getUser() == null ? null : a.getUser().getLoginId(), a.getDate(),
                            a.getScans() == null ? "" : a.getScans().stream()
                                    .map(s -> s.getScanStatus() + " " + s.getScanTime())
                                    .collect(Collectors.joining("; "))));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        activity.record(id, PlatformActivity.EXPORT, null, null,
                people.size() + " employees, " + leaves.size() + " leave requests, " + days.size() + " attendance days");
        return bytes.toByteArray();
    }

    private static <T> void file(ZipOutputStream zip, String name, List<String> header, List<T> rows,
                                 Function<T, String> toRow) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        StringBuilder sb = new StringBuilder("﻿"); // BOM, so Excel reads Khmer text correctly
        sb.append(row(header.toArray())).append("\r\n");
        for (T r : rows) sb.append(toRow.apply(r)).append("\r\n");
        zip.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** One CSV line; values with commas, quotes or line breaks are quoted. Formula-like text is neutralised. */
    static String row(Object... values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            String v = values[i] == null ? "" : Objects.toString(values[i]);
            if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) v = "'" + v;
            if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
                v = "\"" + v.replace("\"", "\"\"") + "\"";
            }
            sb.append(v);
        }
        return sb.toString();
    }
}
