package com.kosign.bizweb_lms.attendance.model;

import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.schedule.model.HourSet;

import com.kosign.bizweb_lms.attendance.model.ScanStatus;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "attendances",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_attendance",
                columnNames = {"user_id", "date"}))
@Data
public class Attendance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false)
    private LocalDate date;

    @ElementCollection
    @CollectionTable(name = "attendance_scans", joinColumns = @JoinColumn(name = "attendance_id"))
    @OrderColumn(name = "scan_order")
    private List<AttendanceScan> scans = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "user_manager_id")
    private ManageUser userManager;

    @ManyToOne
    @JoinColumn(name = "seting_hours_id")
    private HourSet hourSet;

    public void addScan(LocalTime scanTime, ScanStatus scanStatus) {
        scans.add(new AttendanceScan(scanTime, scanStatus));
    }

    public void addScan(LocalTime scanTime, ScanStatus scanStatus, String source, String sourceRef) {
        scans.add(new AttendanceScan(scanTime, scanStatus, source, sourceRef));
    }

}
