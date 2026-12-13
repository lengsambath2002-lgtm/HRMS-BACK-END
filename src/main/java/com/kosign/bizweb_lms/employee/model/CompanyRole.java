package com.kosign.bizweb_lms.employee.model;

import com.kosign.bizweb_lms.employee.model.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A role defined by one company (e.g. "Team Lead", "Payroll Officer").
 * <ul>
 *   <li>{@code baseRole} is the built-in access level the backend checks (USER, MANAGER_ADMIN, HR_ADMIN, CEO).</li>
 *   <li>{@code permissions} decide which management areas the role sees (see RoleService.PERMISSIONS).</li>
 * </ul>
 * Every company gets four built-in roles ({@code system = true}) that cannot be deleted.
 */
@Getter
@Setter
@Entity
@Table(name = "company_role",
        uniqueConstraints = @UniqueConstraint(name = "uk_company_role_org_name", columnNames = {"org_id", "name"}))
public class CompanyRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 50)
    private String orgId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 300)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_role", nullable = false, length = 20)
    private Role baseRole;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "company_role_permission", joinColumns = @JoinColumn(name = "company_role_id"))
    @Column(name = "permission", length = 60)
    private Set<String> permissions = new LinkedHashSet<>();

    @Column(name = "is_system", nullable = false)
    private boolean system;

    /** How much of the organization the role reaches. Null = the default of its access level. */
    @Enumerated(EnumType.STRING)
    @Column(name = "data_scope", length = 20)
    private DataScope dataScope;

    public enum DataScope {
        /** The whole company. */
        COMPANY,
        /** The units they head (or belong to) and every unit below, plus their reports. */
        UNIT_TREE,
        /** Their own unit and their direct reports. */
        OWN_UNIT,
        /** Only themselves. */
        SELF
    }

    /** The reach of this role, defaulting by access level. */
    public DataScope effectiveScope() {
        if (baseRole == Role.HR_ADMIN || baseRole == Role.CEO) return dataScope == null ? DataScope.COMPANY : dataScope;
        if (dataScope != null) return dataScope;
        return baseRole == Role.MANAGER_ADMIN ? DataScope.UNIT_TREE : DataScope.SELF;
    }

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
