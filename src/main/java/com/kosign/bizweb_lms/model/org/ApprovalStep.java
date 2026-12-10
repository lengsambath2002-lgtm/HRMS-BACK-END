package com.kosign.bizweb_lms.model.org;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** One approval level of a workflow and how its approver is found. */
@Getter
@Setter
@Entity
@Table(name = "org_approval_step")
public class ApprovalStep {

    public enum ApproverType {
        /** The employee's reporting manager (current primary assignment, else level-1 manager). */
        REPORTING_MANAGER,
        /** Head of the employee's unit (nearest head up the tree that is not the employee). */
        UNIT_HEAD,
        /** Head of the unit above the employee's unit. */
        PARENT_UNIT_HEAD,
        /** Head of the nearest unit of a given type above the employee (e.g. the Division head). */
        UNIT_TYPE_HEAD,
        /** A company HR admin. */
        HR_ADMIN,
        /** A named person. */
        SPECIFIC_USER
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(optional = false)
    @JoinColumn(name = "workflow_id")
    private ApprovalWorkflow workflow;

    /** 1 = first approver. */
    @Column(nullable = false)
    private Integer level;

    @Enumerated(EnumType.STRING)
    @Column(name = "approver_type", nullable = false, length = 30)
    private ApproverType approverType;

    /** For SPECIFIC_USER. */
    @Column(name = "approver_user_id")
    private Long approverUserId;

    /** For UNIT_TYPE_HEAD: the unit type (e.g. DIVISION). */
    @Column(name = "unit_type", length = 20)
    private String unitType;
}
