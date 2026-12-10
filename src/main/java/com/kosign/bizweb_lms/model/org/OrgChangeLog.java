package com.kosign.bizweb_lms.model.org;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Audit trail of organization changes: who changed which unit, position, grade or assignment, and how. */
@Getter
@Setter
@Entity
@Table(name = "org_change_log", indexes = {
        @Index(name = "ix_org_change_org_time", columnList = "org_id, created_at"),
        @Index(name = "ix_org_change_entity", columnList = "entity_type, entity_id")})
public class OrgChangeLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(length = 2000)
    private String detail;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
