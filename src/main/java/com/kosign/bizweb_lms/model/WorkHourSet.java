package com.kosign.bizweb_lms.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.kosign.bizweb_lms.model.status.WorkType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Entity
@Data
@Table(name = "work_hour_set", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"org_id", "work_type"})
})
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class WorkHourSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WorkType workType;
    /** Company this row belongs to (organization.id). */
    @Column(name = "org_id", length = 64)
    private String orgId;

    @OneToMany(mappedBy = "workHourSet", fetch = FetchType.LAZY, cascade = {}, orphanRemoval = false)
    @JsonIgnoreProperties({"workHourSet", "hibernateLazyInitializer", "handler"})
    @ToString.Exclude
    private List<HourSet> hourSets = new java.util.ArrayList<>();

}
