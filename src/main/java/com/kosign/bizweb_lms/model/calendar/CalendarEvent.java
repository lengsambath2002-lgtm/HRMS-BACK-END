package com.kosign.bizweb_lms.model.calendar;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Something on a company's calendar: a meeting (anyone can organise one), or a company event or
 * company holiday (managed by HR). Who sees it: everyone in the company, or the listed people and
 * the people of the listed units (sub-units included), plus the organiser.
 */
@Getter
@Setter
@Entity
@Table(name = "calendar_event", indexes = @Index(name = "ix_calendar_event_org_start", columnList = "org_id, start_at"))
public class CalendarEvent {

    public enum Type { MEETING, EVENT, HOLIDAY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Type type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(length = 200)
    private String location;

    /** Online meeting link (Google Meet, Zoom, Teams ...). */
    @Column(name = "meeting_link", length = 500)
    private String meetingLink;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(name = "all_day", nullable = false)
    private boolean allDay;

    /** Everyone in the company is invited (company events and holidays always are). */
    @Column(nullable = false)
    private boolean everyone;

    @Column(name = "organizer_id", nullable = false)
    private Long organizerId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "calendar_event_attendee", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "user_id")
    private Set<Long> attendeeIds = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "calendar_event_unit", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "unit_id")
    private Set<Long> unitIds = new LinkedHashSet<>();

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
