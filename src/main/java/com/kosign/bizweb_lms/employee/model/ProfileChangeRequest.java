package com.kosign.bizweb_lms.employee.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** An employee asks HR to change a personal detail HR must confirm (name, date of birth, email...). */
@Entity
@Table(name = "profile_change_request")
@Getter
@Setter
@NoArgsConstructor
public class ProfileChangeRequest {

    public enum Status { PENDING, APPROVED, REJECTED, WITHDRAWN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    /** one of ProfileService.CHECKED_FIELDS */
    @Column(nullable = false, length = 40)
    private String field;

    @Column(name = "old_value", length = 300)
    private String oldValue;

    @Column(name = "new_value", length = 300)
    private String newValue;

    /** why the employee asks (e.g. "married", "typo") */
    @Column(length = 300)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_id")
    private User decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 300)
    private String decisionNote;
}
