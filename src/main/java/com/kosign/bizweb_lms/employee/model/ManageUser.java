package com.kosign.bizweb_lms.employee.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "user_manager")
public class ManageUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "relationship_type")
    private String relationshipType;

    @Column(name = "manager_level", nullable = true, columnDefinition = "integer default 1")
    private Integer managerLevel = 1;

    @ManyToOne
    @JoinColumn(name = "manager_id")
    private User manager;
    @Column(name = "enabled", nullable = false)
    private Boolean enabled = true;

    @Transient
    private boolean hasDeviceRequest;
    
    /**
     * Get manager level, defaulting to 1 if null (for backward compatibility with existing data)
     */
    public Integer getManagerLevel() {
        return managerLevel != null ? managerLevel : 1;
    }
    
    /**
     * Set manager level, ensuring it's never null
     */
    public void setManagerLevel(Integer managerLevel) {
        this.managerLevel = managerLevel != null ? managerLevel : 1;
    }
    
    /**
     * Post-load callback to ensure managerLevel is never null
     */
    @PostLoad
    private void ensureManagerLevel() {
        if (this.managerLevel == null) {
            this.managerLevel = 1;
        }
    }

}
