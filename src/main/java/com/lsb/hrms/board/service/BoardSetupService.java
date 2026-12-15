package com.lsb.hrms.board.service;

import com.lsb.hrms.board.model.Board;
import com.lsb.hrms.board.model.BoardMember;
import com.lsb.hrms.board.repository.BoardMemberRepository;
import com.lsb.hrms.board.repository.BoardRepository;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * The company's boards, which HR (or a role with "board.manage") creates, edits, orders and deletes. There are
 * no built-in boards. Everything is limited to the signed-in user's company.
 */
@Service
@RequiredArgsConstructor
public class BoardSetupService {

    static final int MAX_BOARDS = 50;
    private static final int MAX_NAME = 60;
    private static final int MAX_DESCRIPTION = 300;

    private final BoardRepository boards;
    private final BoardMemberRepository members;
    private final DepartmentRepository departments;
    private final UserRepository users;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    /** Every board of my company, in order, with its post count. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        requireManage();
        String orgId = currentCompany.id();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] r : boards.countPosts(orgId)) counts.put((Long) r[0], (Long) r[1]);
        List<Board> list = boards.findByOrgIdOrderBySortOrderAscIdAsc(orgId);
        Map<Long, List<BoardMember>> invites = invites(list);
        Names names = names(orgId);
        return list.stream()
                .map(b -> {
                    Map<String, Object> m = view(b);
                    m.put("postCount", counts.getOrDefault(b.getId(), 0L));
                    m.putAll(members(invites.getOrDefault(b.getId(), List.of()), names));
                    return m;
                })
                .toList();
    }

    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        requireManage();
        String orgId = currentCompany.id();
        List<Board> all = boards.findByOrgIdOrderBySortOrderAscIdAsc(orgId);
        if (all.size() >= MAX_BOARDS) throw bad("A company can have at most " + MAX_BOARDS + " boards.");
        String name = name(body);
        if (boards.existsByOrgIdAndNameIgnoreCase(orgId, name)) throw bad("A board named \"" + name + "\" already exists.");
        Board b = Board.builder()
                .orgId(orgId)
                .name(name)
                .sortOrder(all.isEmpty() ? 0 : all.get(all.size() - 1).getSortOrder() + 1)
                .createdAt(LocalDateTime.now())
                .build();
        apply(b, body);
        b = boards.save(b);
        saveMembers(b, body);
        return full(b);
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> body) {
        requireManage();
        Board b = own(id);
        if (body.containsKey("name")) {
            String name = name(body);
            if (boards.existsByOrgIdAndNameIgnoreCaseAndIdNot(b.getOrgId(), name, b.getId())) {
                throw bad("A board named \"" + name + "\" already exists.");
            }
            b.setName(name);
        }
        apply(b, body);
        b.setUpdatedAt(LocalDateTime.now());
        b = boards.save(b);
        saveMembers(b, body);
        return full(b);
    }

    /** Departments (with their parent) and active people of my company, to invite to private boards. */
    @Transactional(readOnly = true)
    public Map<String, Object> people() {
        requireManage();
        String orgId = currentCompany.id();
        List<Map<String, Object>> depts = departments.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId).stream()
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("name", d.getName());
                    m.put("parentId", d.getParent() == null ? null : d.getParent().getId());
                    return m;
                })
                .toList();
        List<Map<String, Object>> people = users.findByOrganizationIdAndActiveStatus(orgId).stream()
                .sorted(Comparator.comparing(u -> String.valueOf(u.getFullName()), String.CASE_INSENSITIVE_ORDER))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", u.getId());
                    m.put("name", u.getFullName());
                    m.put("department", u.getDepartment() == null ? null : u.getDepartment().getName());
                    return m;
                })
                .toList();
        return Map.of("departments", depts, "users", people);
    }

    /**
     * Deletes a board. Its posts move to the board {@code moveTo}; a board that still has posts cannot be
     * deleted without one, so no post is lost by mistake.
     */
    @Transactional
    public void delete(Long id, Long moveTo) {
        requireManage();
        Board b = own(id);
        String orgId = b.getOrgId();
        long posts = boards.countPosts(orgId).stream()
                .filter(r -> b.getId().equals(r[0]))
                .mapToLong(r -> (Long) r[1]).sum();
        if (posts > 0) {
            if (moveTo == null) throw bad("This board has " + posts + " posts. Choose a board to move them to.");
            if (moveTo.equals(b.getId())) throw bad("Choose another board to move the posts to.");
            Board target = own(moveTo);
            boards.movePosts(orgId, b.getId(), target.getId());
        }
        boards.delete(b);
    }

    /** New order: the board ids of my company, first to last. Ids not given keep their place after them. */
    @Transactional
    public List<Map<String, Object>> reorder(Map<String, Object> body) {
        requireManage();
        Object raw = body == null ? null : body.get("ids");
        if (!(raw instanceof List<?> ids)) throw bad("ids must be a list of board ids.");
        List<Board> all = new ArrayList<>(boards.findByOrgIdOrderBySortOrderAscIdAsc(currentCompany.id()));
        Map<Long, Board> byId = new HashMap<>();
        all.forEach(b -> byId.put(b.getId(), b));
        List<Board> ordered = new ArrayList<>();
        for (Object o : ids) {
            Long bid;
            try {
                bid = Long.valueOf(String.valueOf(o));
            } catch (NumberFormatException e) {
                throw bad("ids must be a list of board ids.");
            }
            Board b = byId.remove(bid);
            if (b != null) ordered.add(b);
        }
        all.stream().filter(b -> byId.containsKey(b.getId())).forEach(ordered::add);
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).setSortOrder(i);
        boards.saveAll(ordered);
        return list();
    }

    // ------------------------------------------------------------------ helpers

    /** A board with its invitations. */
    private Map<String, Object> full(Board b) {
        Map<String, Object> m = view(b);
        m.putAll(members(invites(List.of(b)).getOrDefault(b.getId(), List.of()), names(b.getOrgId())));
        return m;
    }

    private Map<Long, List<BoardMember>> invites(List<Board> list) {
        Map<Long, List<BoardMember>> m = new HashMap<>();
        if (list.isEmpty()) return m;
        for (BoardMember x : members.findByBoardIdIn(list.stream().map(Board::getId).toList())) {
            m.computeIfAbsent(x.getBoardId(), k -> new ArrayList<>()).add(x);
        }
        return m;
    }

    private record Names(Map<Long, String> depts, Map<Long, String> users) {
    }

    private Names names(String orgId) {
        Map<Long, String> d = new HashMap<>();
        for (Department x : departments.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId)) d.put(x.getId(), x.getName());
        Map<Long, String> u = new HashMap<>();
        for (User x : users.findByOrganizationIdAndActiveStatus(orgId)) u.put(x.getId(), x.getFullName());
        return new Names(d, u);
    }

    /** { departments: [{id, name}], users: [{id, name}] }; people who left or removed units are skipped. */
    private static Map<String, Object> members(List<BoardMember> list, Names names) {
        List<Map<String, Object>> d = new ArrayList<>();
        List<Map<String, Object>> u = new ArrayList<>();
        for (BoardMember m : list) {
            boolean dept = BoardMember.DEPARTMENT.equals(m.getMemberType());
            String name = (dept ? names.depts : names.users).get(m.getMemberId());
            if (name == null) continue;
            (dept ? d : u).add(Map.of("id", m.getMemberId(), "name", name));
        }
        return Map.of("departments", d, "users", u);
    }

    /** Replaces the invitations when departmentIds or userIds is given; only my company's units and people. */
    private void saveMembers(Board b, Map<String, Object> body) {
        // nothing about who sees it changed (e.g. only shown on/off): keep the invitations
        if (!body.containsKey("departmentIds") && !body.containsKey("userIds") && !body.containsKey("visibility")) return;
        String orgId = b.getOrgId();
        Set<Long> deptIds = ids(body.get("departmentIds"));
        Set<Long> userIds = ids(body.get("userIds"));
        if (!body.containsKey("departmentIds") || !body.containsKey("userIds")) {
            // keep the side not given
            for (BoardMember m : members.findByBoardIdIn(List.of(b.getId()))) {
                if (!body.containsKey("departmentIds") && BoardMember.DEPARTMENT.equals(m.getMemberType())) deptIds.add(m.getMemberId());
                if (!body.containsKey("userIds") && BoardMember.USER.equals(m.getMemberType())) userIds.add(m.getMemberId());
            }
        }
        Set<Long> okDepts = new HashSet<>();
        departments.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId).forEach(d -> okDepts.add(d.getId()));
        Set<Long> okUsers = new HashSet<>();
        users.findByOrganizationIdAndActiveStatus(orgId).forEach(u -> okUsers.add(u.getId()));
        if (!okDepts.containsAll(deptIds)) throw bad("A chosen department is not in your company.");
        if (!okUsers.containsAll(userIds)) throw bad("A chosen person is not an active employee of your company.");
        if (Board.PRIVATE.equals(b.getVisibility()) && deptIds.isEmpty() && userIds.isEmpty()) {
            throw bad("Select at least one department or employee who can see this board.");
        }
        members.deleteByBoardId(b.getId());
        members.flush();
        if (!Board.PRIVATE.equals(b.getVisibility())) return; // a public board keeps no invitations
        List<BoardMember> rows = new ArrayList<>();
        deptIds.forEach(id -> rows.add(BoardMember.builder().boardId(b.getId()).memberType(BoardMember.DEPARTMENT).memberId(id).build()));
        userIds.forEach(id -> rows.add(BoardMember.builder().boardId(b.getId()).memberType(BoardMember.USER).memberId(id).build()));
        members.saveAll(rows);
    }

    private static Set<Long> ids(Object o) {
        Set<Long> out = new LinkedHashSet<>();
        if (o == null) return out;
        if (!(o instanceof List<?> l)) throw bad("departmentIds and userIds must be lists of ids.");
        if (l.size() > 2000) throw bad("Too many invitations.");
        for (Object x : l) {
            try {
                out.add(Long.valueOf(String.valueOf(x)));
            } catch (NumberFormatException e) {
                throw bad("departmentIds and userIds must be lists of ids.");
            }
        }
        return out;
    }

    static Map<String, Object> view(Board b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("name", b.getName());
        m.put("description", b.getDescription());
        m.put("color", b.getColor());
        m.put("sortOrder", b.getSortOrder());
        m.put("active", b.getActive());
        m.put("visibility", b.getVisibility());
        m.put("whoCanPost", b.getWhoCanPost());
        m.put("allowComments", b.getAllowComments());
        m.put("allowReactions", b.getAllowReactions());
        return m;
    }

    private static void apply(Board b, Map<String, Object> body) {
        if (body.containsKey("description")) {
            String d = str(body.get("description"));
            if (d.length() > MAX_DESCRIPTION) throw bad("The description can be at most " + MAX_DESCRIPTION + " characters.");
            b.setDescription(d.isEmpty() ? null : d);
        }
        if (body.containsKey("color")) {
            String c = str(body.get("color"));
            if (!c.matches("#[0-9a-fA-F]{6}")) throw bad("color must look like #596AF4.");
            b.setColor(c.toUpperCase(Locale.ROOT));
        }
        if (body.containsKey("whoCanPost")) {
            String w = str(body.get("whoCanPost")).toUpperCase(Locale.ROOT);
            if (!w.equals(Board.POST_MANAGERS) && !w.equals(Board.POST_EVERYONE)) {
                throw bad("whoCanPost must be MANAGERS or EVERYONE.");
            }
            b.setWhoCanPost(w);
        }
        if (body.containsKey("visibility")) {
            String v = str(body.get("visibility")).toUpperCase(Locale.ROOT);
            if (!v.equals(Board.PUBLIC) && !v.equals(Board.PRIVATE)) throw bad("visibility must be PUBLIC or PRIVATE.");
            b.setVisibility(v);
        }
        if (body.containsKey("active")) b.setActive(bool(body.get("active")));
        if (body.containsKey("allowComments")) b.setAllowComments(bool(body.get("allowComments")));
        if (body.containsKey("allowReactions")) b.setAllowReactions(bool(body.get("allowReactions")));
    }

    private static String name(Map<String, Object> body) {
        String n = body == null ? "" : str(body.get("name"));
        if (n.isEmpty()) throw bad("Give the board a name.");
        if (n.length() > MAX_NAME) throw bad("The name can be at most " + MAX_NAME + " characters.");
        return n;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        String s = str(o);
        if (s.equalsIgnoreCase("true")) return true;
        if (s.equalsIgnoreCase("false")) return false;
        throw bad("Expected true or false.");
    }

    private Board own(Long id) {
        return boards.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Board not found."));
    }

    private void requireManage() {
        if (!roleService.has(BoardService.PERM_BOARD)) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR can manage boards.");
        }
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
