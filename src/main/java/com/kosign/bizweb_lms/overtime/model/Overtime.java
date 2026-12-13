package com.kosign.bizweb_lms.overtime.model;


import com.kosign.bizweb_lms.overtime.model.OverTimeType;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import jakarta.persistence.*;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@Entity
@Data
@Table(name = "overtime")
public class Overtime {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private LocalDate requestDate;
    @Column(nullable = false)
    private LocalDate overtimeDate;
    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;
    private OverTimeType overTimeType;
    @Column
    private String duration;

    private String reason;

    @Column(nullable = false)
    private OverTimeStatus status;


    @ManyToMany
    @JoinTable(
            name = "ot_approvers",
            joinColumns = @JoinColumn(name = "overTime_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id")          
    )
    private List<User> approver;

    @ManyToOne
    @JoinColumn(name = "ot_referrers_id")
    private User referrers;

    private LocalDate approvedDate;
    private LocalDate rejectedDate;

    @ElementCollection
    @CollectionTable(name = "overtime_manager_approvals", joinColumns = @JoinColumn(name = "overtime_id"))
    @MapKeyJoinColumn(name = "manager_id")
    @Column(name = "status")
    private Map<User, OverTimeStatus> managerApprovals = new HashMap<>();

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime createdDate;

    @LastModifiedDate
    private LocalDateTime lastUpdatedDate;


}