package com.kosign.bizweb_lms.schedule.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import lombok.ToString;

@Entity
@Table(name = "seting_hours")
@Data
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class HourSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false)
    private String startWorkTime;
    
    @Column(nullable = false)
    private String endWorkTime;
    /** Company this row belongs to (organization.id). */
    /**
     * Set for flexible schedules (to the schedule's length): people may start up to this many minutes after the
     * start time and still be on time, then stay the schedule's full length from arrival. Null = fixed hours.
     */
    @Column(name = "flex_minutes")
    private Integer flexMinutes;
    @Column(name = "org_id", length = 64)
    private String orgId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "work_hour_set_id")
    @JsonIgnoreProperties({"hourSets", "hibernateLazyInitializer", "handler"})
    @ToString.Exclude
    private WorkHourSet workHourSet;
}
