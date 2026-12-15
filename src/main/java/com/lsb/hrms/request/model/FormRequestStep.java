package com.lsb.hrms.request.model;

import com.lsb.hrms.employee.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** One approver of a request, level 1 first. decision is null until they decide. */
@Getter
@Setter
@Entity
@Table(name = "form_request_step")
public class FormRequestStep {

    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private FormRequest request;

    @Column(nullable = false)
    private int level;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "approver_id", nullable = false)
    private User approver;

    @Column(length = 10)
    private String decision;

    @Column(columnDefinition = "text")
    private String comment;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
}
