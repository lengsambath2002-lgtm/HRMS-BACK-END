package com.kosign.bizweb_lms.leave.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.schedule.model.WorkShift;
import jakarta.persistence.*;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Entity
@Data
@Table(name = "leave")
public class Leave {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveType leaveType;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    private String reason;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private LeaveStatus status;

    @Column(nullable = false)
    private LocalDate appliedDate;

    private LocalDate approvedDate;
    private LocalDate rejectedDate;
    @Column(nullable = false)
    private WorkShift startShift;
    @Column(nullable = false)
    private WorkShift endShift;
    @ManyToMany
    @JoinTable(
            name = "leave_approvers",
            joinColumns = @JoinColumn(name = "leave_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id")
    )
    private List<User> approver;

    @ManyToOne
    @JoinColumn(name = "leave_referrers_id")
    private User referrers;

    @Column(nullable = false)
    private Double workDayFraction;

    private String file;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt ;

    @ElementCollection
    @CollectionTable(name = "leave_manager_approvals", joinColumns = @JoinColumn(name = "leave_id"))
    @MapKeyJoinColumn(name = "manager_id")
    @Column(name = "status")
    private Map<User, LeaveStatus> managerApprovals = new HashMap<>();


}

