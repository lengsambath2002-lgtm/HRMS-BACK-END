package com.kosign.bizweb_lms.calendar.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Entity
@Data
@Table(name = "public_holidays")
public class Public_Holiday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;  // Use Long for the id
    private String name;
    private String day;
    private String date;
    /** Company this row belongs to (organization.id). */
    @Column(name = "org_id", length = 64)
    private String orgId;
}
