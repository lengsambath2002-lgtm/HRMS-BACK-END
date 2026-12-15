package com.lsb.hrms.board.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One person's reaction of one type (LIKE, LOVE, ...) to a board post. */
@Entity
@Table(name = "board_reactions",
        uniqueConstraints = @UniqueConstraint(name = "board_reactions_once", columnNames = {"post_id", "user_id", "type"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BoardReaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
