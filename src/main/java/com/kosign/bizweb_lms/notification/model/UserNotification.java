package com.kosign.bizweb_lms.notification.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;


@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity(name = "user_notification")
public class UserNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long notificationId;

    @NotNull
    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
     private String content;

    @NotNull
    @Column(nullable = false)
    private String type;

    @NotNull
    @Column(nullable = false)
    private String status;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdDate;

    @OneToMany(mappedBy = "notification", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JsonIgnore
    private List<UserNotificationReceiver> receivers;
    private Long requestId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "sender_id")
//    @JsonBackReference
    private User sender;

//    @Column(nullable = false)
    private String duration;

//    @Column(nullable = false)
    private LocalDate startDate;
//    @Column(nullable = false)
    private LocalDate endDate;

    @Transient
    private Boolean isRead;

}

