package com.lsb.hrms.board.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/** Boards a person pinned to the top of their own list. */
@Component
@RequiredArgsConstructor
public class BoardPins {

    private final JdbcTemplate jdbc;

    public Set<Long> of(Long userId) {
        return new HashSet<>(jdbc.queryForList("SELECT board_id FROM board_pins WHERE user_id = ?", Long.class, userId));
    }

    public void set(Long boardId, Long userId, boolean pinned) {
        if (pinned) {
            jdbc.update("INSERT INTO board_pins (board_id, user_id) VALUES (?, ?) ON CONFLICT (board_id, user_id) DO NOTHING",
                    boardId, userId);
        } else {
            jdbc.update("DELETE FROM board_pins WHERE board_id = ? AND user_id = ?", boardId, userId);
        }
    }
}
