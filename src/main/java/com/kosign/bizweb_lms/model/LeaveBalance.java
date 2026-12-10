package com.kosign.bizweb_lms.model;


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

}