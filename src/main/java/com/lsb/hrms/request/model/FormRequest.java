package com.lsb.hrms.request.model;

import com.lsb.hrms.employee.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * One filled-in request form. The form's name, kind, colour and fields are copied in when it is sent,
 * so a later change to the form never changes what was sent.
 */
@Getter
@Setter
@Entity
@Table(name = "form_request")
public class FormRequest {

    public enum Status { PENDING, IN_APPROVAL, APPROVED, REJECTED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "form_id")
    private RequestForm form;

    @Column(name = "form_name", nullable = false, length = 120)
    private String formName;

    @Column(name = "form_kind", nullable = false, length = 30)
    private String formKind;

    @Column(name = "form_color", length = 16)
    private String formColor;

    @Column(name = "fields_json", nullable = false, columnDefinition = "text")
    private String fieldsJson;

    @Column(name = "values_json", nullable = false, columnDefinition = "text")
    private String valuesJson;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_id")
    private User decidedBy;

    @Column(name = "decision_note", columnDefinition = "text")
    private String decisionNote;

    /** What approving changed (e.g. the corrected attendance), for the record. */
    @Column(name = "applied_note", columnDefinition = "text")
    private String appliedNote;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("level ASC")
    private List<FormRequestStep> steps = new ArrayList<>();

    public boolean isOpen() {
        return status == Status.PENDING || status == Status.IN_APPROVAL;
    }
}
