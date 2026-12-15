package com.lsb.hrms.board;

import com.lsb.hrms.board.model.Board;
import com.lsb.hrms.board.service.BoardAccess;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.org.model.Department;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BoardAccessTest {

    private static User user(long id, Long deptId) {
        User u = new User();
        u.setId(id);
        if (deptId != null) {
            Department d = new Department();
            d.setId(deptId);
            u.setDepartment(d);
        }
        return u;
    }

    private static Board board(String visibility, boolean active) {
        return Board.builder().id(1L).visibility(visibility).active(active).build();
    }

    // units: 10 = IT, 11 = IT / Dev (under IT), 20 = Sales
    private static BoardAccess.Invites invites(Set<Long> users, Set<Long> depts) {
        Map<Long, Long> parent = new HashMap<>();
        parent.put(10L, null);
        parent.put(11L, 10L);
        parent.put(20L, null);
        return new BoardAccess.Invites(Map.of(1L, users), Map.of(1L, depts), parent);
    }

    @Test
    void publicBoardIsForEveryone() {
        assertTrue(invites(Set.of(), Set.of()).sees(board(Board.PUBLIC, true), user(5, 20L)));
    }

    @Test
    void hiddenBoardIsForNobody() {
        assertFalse(invites(Set.of(5L), Set.of()).sees(board(Board.PUBLIC, false), user(5, 20L)));
    }

    @Test
    void privateBoardIsForInvitedPeopleAndDepartmentsWithSubUnits() {
        BoardAccess.Invites inv = invites(Set.of(7L), Set.of(10L));
        Board b = board(Board.PRIVATE, true);
        assertTrue(inv.sees(b, user(7, null)), "invited person");
        assertTrue(inv.sees(b, user(8, 10L)), "in the invited unit");
        assertTrue(inv.sees(b, user(9, 11L)), "in a sub-unit of it");
        assertFalse(inv.sees(b, user(12, 20L)), "another unit");
        assertFalse(inv.sees(b, user(13, null)), "no unit, not invited");
    }
}
