package com.kosign.bizweb_lms.leave.model;

import com.kosign.bizweb_lms.employee.model.User;


import jakarta.persistence.*;
import lombok.*;

@Entity
@Data
@Builder
@Table(name = "leave_balance")
@RequiredArgsConstructor
@AllArgsConstructor
public class LeaveBalance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveType leaveType;

    @Column(nullable = false)
    private Double balanceDay;

    @Column(nullable = false)
    private Integer year;

    /** First day these days can be used (null = from 1 January of the year). */
    @Column(name = "valid_from")
    private java.time.LocalDate validFrom;

    /** Last day these days can be used; after it the balance has expired (null = 31 December of the year). */
    @Column(name = "valid_until")
    private java.time.LocalDate validUntil;

}