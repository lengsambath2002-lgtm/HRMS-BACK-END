package com.lsb.hrms.notification.model;

import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.org.model.Organization;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "announcements")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Announcement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @ElementCollection
    @CollectionTable(name = "announcement_attachments", joinColumns = @JoinColumn(name = "announcement_id"))
    @Column(name = "attachment_path")
    @Builder.Default
    private List<String> attachments = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    /** Board category (GENERAL, NEWS, POLICY, EVENT, HOLIDAY); null on posts made before the board. */
    @Column(name = "category", length = 20)
    private String category;

    /** The board it is posted on; null on posts made before boards (shown on the company's first board). */
    @Column(name = "board_id")
    private Long boardId;

    /** TEXT (plain, old posts) or HTML (cleaned on save; see BoardHtml). */
    @Column(name = "content_format", nullable = false, length = 10)
    @Builder.Default
    private String contentFormat = "TEXT";

    /** Saved but not published: only its writer sees it. */
    @Column(name = "is_draft", nullable = false)
    @Builder.Default
    private Boolean isDraft = false;

    /** A private question: only its writer and HR see it. */
    @Column(name = "is_private", nullable = false)
    @Builder.Default
    private Boolean isPrivate = false;

    /** Employees confirm they have read it ("I have read this"). */
    @Column(name = "must_read", nullable = false)
    @Builder.Default
    private Boolean mustRead = false;

    /** When HR last reminded the people who have not confirmed yet. */
    @Column(name = "reminded_at")
    private LocalDateTime remindedAt;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "is_pinned", nullable = false)
    @Builder.Default
    private Boolean isPinned = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
