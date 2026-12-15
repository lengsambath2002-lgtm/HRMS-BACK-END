package com.lsb.hrms.board.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Someone confirmed they have read a must-read post. */
@Entity
@Table(name = "board_acks")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BoardAck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "acked_at", nullable = false)
    private LocalDateTime ackedAt;
}
