package com.lsb.hrms.board.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** One board of a company (e.g. General, HR News) and its settings. Posts point to it by board_id. */
@Entity
@Table(name = "boards")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Board {

    public static final String POST_MANAGERS = "MANAGERS";
    public static final String POST_EVERYONE = "EVERYONE";
    public static final String PUBLIC = "PUBLIC";
    public static final String PRIVATE = "PRIVATE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false)
    private String orgId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(nullable = false, length = 7)
    @Builder.Default
    private String color = "#596AF4";

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    /** Off: hidden from employees (HR still sees it and its posts). */
    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    /** PUBLIC: everyone in the company; PRIVATE: only invited departments and people (HR always). */
    @Column(nullable = false, length = 10)
    @Builder.Default
    private String visibility = PUBLIC;

    @Column(name = "who_can_post", nullable = false, length = 20)
    @Builder.Default
    private String whoCanPost = POST_MANAGERS;

    @Column(name = "allow_comments", nullable = false)
    @Builder.Default
    private Boolean allowComments = true;

    @Column(name = "allow_reactions", nullable = false)
    @Builder.Default
    private Boolean allowReactions = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
