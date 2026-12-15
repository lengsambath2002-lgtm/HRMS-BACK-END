package com.lsb.hrms.org.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.lsb.hrms.org.model.OrgUnitType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * An organization unit of a company: group, company, branch, division, department, section, team...
 * Kept in the historical {@code department} table so all existing code that reads an employee's
 * department keeps working; {@link #unitType} says what kind of unit it is and {@link #parent}
 * places it in the company's tree.
 */
@Entity
@Data
// A unit already loaded as another unit's lazy parent is a Hibernate proxy; skip its proxy fields in JSON.
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@EqualsAndHashCode(exclude = {"organization", "parent"})
@ToString(exclude = {"organization", "parent"})
@Table(name = "department", indexes = {
        @Index(name = "ix_department_org_parent", columnList = "organization_id, parent_id")
})
public class Department {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @ManyToOne
    @JoinColumn(name = "organization_id", nullable = false)
    // only who the unit belongs to; the company's settings (map position, sign-in domains, machine sync) stay out
    @com.fasterxml.jackson.annotation.JsonIncludeProperties({"id", "name", "code"})
    private Organization organization;

    @Column(name = "department_code")
    private String departmentCode;

    /** Legacy text link to the parent's code; kept in step with {@link #parent}. */
    @Column(name = "parent_department_code")
    private String parentDepartmentCode;

    /** Kind of unit; null in old rows means DEPARTMENT. */
    @Enumerated(EnumType.STRING)
    @Column(name = "unit_type", length = 20)
    private OrgUnitType unitType;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Department parent;

    /** The unit's head (manager); approves for its members. */
    @Column(name = "head_user_id")
    private Long headUserId;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Column(name = "active")
    private Boolean active;

    @Column(length = 500)
    private String description;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public OrgUnitType getUnitTypeOrDefault() {
        return unitType == null ? OrgUnitType.DEPARTMENT : unitType;
    }

    public boolean isActiveUnit() {
        return active == null || active;
    }

    public Long getParentId() {
        return parent == null ? null : parent.getId();
    }

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
        if (unitType == null) unitType = OrgUnitType.DEPARTMENT;
        if (active == null) active = true;
        if (sortOrder == null) sortOrder = 0;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
