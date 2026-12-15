package com.lsb.hrms.board.service;

import com.lsb.hrms.board.model.Board;
import com.lsb.hrms.board.model.BoardMember;
import com.lsb.hrms.board.repository.BoardMemberRepository;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.repository.DepartmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Who may see which board. Public boards: everyone in the company. Private boards: the people invited
 * directly and everyone in an invited department or any of its sub-units. HR (board managers) see all boards,
 * which the callers check themselves.
 */
@Component
@RequiredArgsConstructor
public class BoardAccess {

    private final BoardMemberRepository members;
    private final DepartmentRepository departments;

    /** Invitations of a set of boards, ready to check people against. */
    public Invites load(String orgId, Collection<Board> boards) {
        List<Long> privateIds = boards.stream()
                .filter(b -> Board.PRIVATE.equals(b.getVisibility()))
                .map(Board::getId).toList();
        Map<Long, Set<Long>> users = new HashMap<>();
        Map<Long, Set<Long>> depts = new HashMap<>();
        if (!privateIds.isEmpty()) {
            for (BoardMember m : members.findByBoardIdIn(privateIds)) {
                (BoardMember.USER.equals(m.getMemberType()) ? users : depts)
                        .computeIfAbsent(m.getBoardId(), k -> new HashSet<>()).add(m.getMemberId());
            }
        }
        // child -> parent, to find whether someone's unit sits under an invited department
        Map<Long, Long> parent = new HashMap<>();
        if (!depts.isEmpty()) {
            for (Department d : departments.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId)) {
                parent.put(d.getId(), d.getParent() == null ? null : d.getParent().getId());
            }
        }
        return new Invites(users, depts, parent);
    }

    public record Invites(Map<Long, Set<Long>> users, Map<Long, Set<Long>> depts, Map<Long, Long> parent) {

        /** Whether this person may see the board (not counting HR's own access). */
        public boolean sees(Board b, User u) {
            if (!Boolean.TRUE.equals(b.getActive())) return false;
            if (!Board.PRIVATE.equals(b.getVisibility())) return true;
            if (users.getOrDefault(b.getId(), Set.of()).contains(u.getId())) return true;
            Set<Long> invited = depts.getOrDefault(b.getId(), Set.of());
            if (invited.isEmpty() || u.getDepartment() == null) return false;
            Long d = u.getDepartment().getId();
            for (int guard = 0; d != null && guard < 50; guard++) {
                if (invited.contains(d)) return true;
                d = parent.get(d);
            }
            return false;
        }
    }
}
