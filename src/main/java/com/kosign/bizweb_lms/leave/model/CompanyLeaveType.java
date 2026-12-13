package com.kosign.bizweb_lms.leave.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A company's own setting for a leave type: whether it is offered and how many days a year
 * a new employee gets. Leave types themselves (ANNUAL_LEAVE, SICK_LEAVE, ...) are shared;
 * without a row here a company uses the type's standard days.
 */
@Entity
@Data
@NoArgsConstructor
@Table(name = "company_leave_type",
        uniqueConstraints = @UniqueConstraint(columnNames = {"org_id", "leave_type_id"}))
public class CompanyLeaveType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(name = "leave_type_id", nullable = false, length = 36)
    private String leaveTypeId;

    @Column(name = "default_balance_day", nullable = false)
    private Double defaultBalanceDay;

    @Column(nullable = false)
    private boolean enabled = true;
}
