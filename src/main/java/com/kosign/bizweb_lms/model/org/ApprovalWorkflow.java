package com.kosign.bizweb_lms.model.org;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Who approves a kind of request (leave, overtime...) for employees of a unit and the units below it.
 * The workflow of the nearest unit up the tree wins; one with no unit is the company default.
 * Without any workflow the employee's manually assigned managers approve (the old behaviour).
 */
@Getter
@Setter
@Entity
@Table(name = "org_approval_workflow", indexes = @Index(name = "ix_workflow_org_type", columnList = "org_id, request_type"))
public class ApprovalWorkflow {

    public enum RequestType { LEAVE, OVERTIME, ATTENDANCE, HR_REQUEST }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20)
    private RequestType requestType;

    /** Unit (and its sub-units) the workflow applies to; null = whole company. */
    @Column(name = "unit_id")
    private Long unitId;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "workflow", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("level ASC")
    private List<ApprovalStep> steps = new ArrayList<>();

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
