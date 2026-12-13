package com.kosign.bizweb_lms.notification.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.time.ZonedDateTime;

@Builder
@Entity
@Getter
@Setter
@Table(name = "user_notification_receivers")
@NoArgsConstructor
@AllArgsConstructor
public class UserNotificationReceiver {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "notification_id", nullable = false)
     private UserNotification notification;

    @ManyToOne
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

//    @Enumerated(EnumType.STRING)
//    private LeaveStatus status;
    private String status;

//
//    @Column(name = "is_approve")
//    private Boolean isApprove = false;

    @Column(name = "is_read",nullable = false)
    @Builder.Default
    private Boolean isRead = false;

    private LocalDateTime createdDate;

    private LocalDateTime updatedDate;
}


