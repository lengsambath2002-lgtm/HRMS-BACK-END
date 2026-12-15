package com.lsb.hrms.board.model;

import jakarta.persistence.*;
import lombok.*;

/** Someone invited to a private board: a department (and its sub-units) or one person. */
@Entity
@Table(name = "board_members")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BoardMember {

    public static final String DEPARTMENT = "DEPARTMENT";
    public static final String USER = "USER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Column(name = "member_type", nullable = false, length = 12)
    private String memberType;

    @Column(name = "member_id", nullable = false)
    private Long memberId;
}
