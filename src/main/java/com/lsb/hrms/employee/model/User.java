package com.lsb.hrms.employee.model;

import com.lsb.hrms.attendance.model.AttException;
import com.lsb.hrms.notification.model.UserNotification;
import com.lsb.hrms.notification.model.UserNotificationReceiver;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.schedule.model.HourSet;


import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.lsb.hrms.device.model.MultiDevice;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.TopikLevel;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Data
@EqualsAndHashCode(exclude = {"department", "organization", "manageUsers", "updatedBy", "notificationSender", "userNotificationReceivers", "attExceptions"})
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String fullName;

    @Column(name = "hired_date")
    private LocalDate hiredDate;

    @ManyToOne
    @JoinColumn(name = "department_id")
    private Department department;
    private String email;
    private String phone;
    private String position ;

    @Column(name = "profile_photo")
    private String profilePhoto;
    @Column(name = "login_id")
    private String loginId;
    @JoinColumn(name = "organization_id")
    @ManyToOne
    @JsonIgnore  // This will prevent it from being included in the response
    private Organization organization;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();
    @ManyToOne
    @JoinColumn(name = "default_work_hourSet_id")
    private HourSet default_work_hour;

    @OneToMany(mappedBy = "sender", cascade = CascadeType.ALL)
    @JsonIgnore
    @JsonManagedReference
    private List<UserNotification> notificationSender;

    @OneToMany(mappedBy = "receiver")
    @JsonIgnore
    private List<UserNotificationReceiver> userNotificationReceivers;

    @Column(name = "code_expiration")
    @JsonIgnore // internal (old OTP expiry); never sent to clients
    private LocalDateTime codeExpiration;

    @Column(name = "internal_id")
    private String internalId;

    @Column(name = "job_type")
    private String jobType;

    @Column(name = "topik_level")
    @Enumerated(EnumType.STRING)
    private TopikLevel topikLevel;

    @Column(name = "edu")
    private String edu;

    @Column(name = "khmerName")
    private String khmerName;

    @Column(name = "koreanName")
    private String koreanName;

    @Column(name = "gender")
    private String gender;

    @Column(name = "date_of_birth")
    private String dateOfBirth;

    /** self-service contact details (the employee keeps these up to date) */
    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "emergency_contact_name", length = 120)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 40)
    private String emergencyContactPhone;

    @Override
    public String toString() {
        return "Department{" +
                "id=" + id +
                ", name='" + name + '\'' +
                '}';
    }

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore // Prevents infinite recursion
    private List<ManageUser> manageUsers;

    @ManyToOne
    @JoinColumn(name = "contract_id")
    private Contract contract;

    @Column(name = "remark")
    private String remark;

    // User.java
    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<AttException> attExceptions = new ArrayList<>();

    @Column(name = "available_checking")
    private String availableChecking;

    @Column(name = "multi_devices")
    @Enumerated(EnumType.STRING)
    private MultiDevice multiDevices;

    @ManyToOne
    @JoinColumn(name = "updated_by")
    @JsonBackReference
    @JsonIgnore // another employee's full record (contact details); lists use the DTO's updatedBy name instead
    private User updatedBy;

    @Column(name = "update_at")
    private LocalDate updatedAt;

    @Column(name = "active_status",nullable = false)
    private String activeStatus;

    /** Company-defined role (company_role.id). Its base access level is mirrored in {@link #roles}. */
    @Column(name = "company_role_id")
    private Long companyRoleId;
}