package com.kosign.bizweb_lms.org.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** A career grade of a company on a career track (Entry ... Expert). Higher rank = more senior. */
@Getter
@Setter
@Entity
@Table(name = "org_career_grade",
        uniqueConstraints = @UniqueConstraint(name = "uk_career_grade_org_code", columnNames = {"org_id", "code"}),
        indexes = @Index(name = "ix_career_grade_org", columnList = "org_id"))
public class CareerGrade {

    /** Management track (people leaders) or individual contributor track. */
    public enum Track { MANAGEMENT, INDIVIDUAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Track track;

    /** Order within the track: 1 is the entry grade. */
    @Column(name = "sort_rank", nullable = false)
    private Integer rank;

    @Column(nullable = false)
    private boolean active = true;
}
