package com.kosign.bizweb_lms.model.org;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** While it is active, requests that would go to {@code delegatorId} go to {@code delegateId} instead. */
@Getter
@Setter
@Entity
@Table(name = "org_approval_delegation", indexes = @Index(name = "ix_delegation_org_delegator", columnList = "org_id, delegator_id"))
public class ApprovalDelegation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(name = "delegator_id", nullable = false)
    private Long delegatorId;

    @Column(name = "delegate_id", nullable = false)
    private Long delegateId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** Only this kind of request; null = all kinds. */
    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", length = 20)
    private ApprovalWorkflow.RequestType requestType;

    @Column(length = 300)
    private String reason;

    @Column(nullable = false)
    private boolean active = true;

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public boolean appliesOn(LocalDate day, ApprovalWorkflow.RequestType type) {
        return active && !day.isBefore(startDate) && !day.isAfter(endDate)
                && (requestType == null || requestType == type);
    }
}
