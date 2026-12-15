package com.lsb.hrms.board.service;

import com.lsb.hrms.board.model.Board;
import com.lsb.hrms.board.model.BoardAck;
import com.lsb.hrms.board.model.BoardComment;
import com.lsb.hrms.board.model.BoardRead;
import com.lsb.hrms.board.model.BoardReaction;
import com.lsb.hrms.board.repository.BoardAckRepository;
import com.lsb.hrms.board.repository.BoardCommentRepository;
import com.lsb.hrms.board.repository.BoardReactionRepository;
import com.lsb.hrms.board.repository.BoardReadRepository;
import com.lsb.hrms.board.repository.BoardRepository;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.notification.dto.AnnouncementResponseDto;
import com.lsb.hrms.notification.model.Announcement;
import com.lsb.hrms.notification.repository.AnnouncementRepository;
import com.lsb.hrms.notification.service.AnnouncementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The company's boards and their posts (announcements), with comments, reactions and who has read them.
 * HR and roles with "board.manage" create the boards (see {@link BoardSetupService}), write, pin and hide
 * posts on any board, see hidden boards and posts, delete any comment and see who has read a post. Employees
 * read the shown boards, post where a board lets everyone post, edit and delete their own posts, and comment
 * and react where the board allows it. Everything is limited to the signed-in user's company.
 */
@Service
@RequiredArgsConstructor
public class BoardService {

    public static final String PERM_BOARD = "board.manage";
    /** The first one is the default. */
    public static final List<String> CATEGORIES = List.of("GENERAL", "NEWS", "POLICY", "EVENT", "HOLIDAY");
    public static final List<String> REACTIONS = List.of("LIKE", "LOVE", "CELEBRATE", "THANKS", "WOW");
    private static final int MAX_COMMENT = 2000;
    private static final int MAX_TITLE = 200;
    private static final int MAX_CONTENT = 200_000;
    private static final String HTML = "HTML";

    private final AnnouncementRepository posts;
    private final BoardRepository boards;
    private final BoardAccess access;
    private final BoardAckRepository acks;
    private final BoardPins pins;
    private final BoardNotifier notifier;
    private final AnnouncementService announcements;
    private final BoardCommentRepository comments;
    private final BoardReactionRepository reactions;
    private final BoardReadRepository reads;
    private final UserRepository users;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    /** A category from a request: blank means GENERAL; anything not in {@link #CATEGORIES} is refused. */
    public static String category(String value) {
        if (value == null || value.isBlank()) return CATEGORIES.get(0);
        String c = value.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(c)) throw bad("Unknown category. Use one of " + CATEGORIES + ".");
        return c;
    }

    // ------------------------------------------------------------------ read

    /** The lists on the Board page. */
    public static final List<String> VIEWS = List.of("ALL", "UNREAD", "CONFIRM", "MINE", "DRAFTS");
    private static final int MAX_PAGE = 100;

    /**
     * The boards I can see, the numbers for each list, and one page of posts (pinned first, newest first).
     * boardId: only that board; view: ALL (published), UNREAD, CONFIRM (must read, not confirmed by me), MINE,
     * DRAFTS (mine); q: words in the title or text; page from 0, size up to 100.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> list(Long boardId, String view, String q, int page, int size) {
        String v = view == null || view.isBlank() ? "ALL" : view.trim().toUpperCase(Locale.ROOT);
        if (!VIEWS.contains(v)) throw bad("view must be one of " + VIEWS + ".");
        if (page < 0) throw bad("page must be 0 or more.");
        if (size < 1 || size > MAX_PAGE) throw bad("size must be 1 to " + MAX_PAGE + ".");

        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        List<Announcement> all = posts.findByOrganizationOrderByIsPinnedDescCreatedAtDesc(currentCompany.organization())
                .stream().filter(p -> canSee(p, bs, me, manager)).toList();
        List<Long> allIds = all.stream().map(Announcement::getId).toList();
        // only "read by me" and "confirmed by me" for every post; the rest just for the page shown
        Set<Long> readByMe = allIds.isEmpty() ? Set.of() : reads.findByUserIdAndPostIdIn(me.getId(), allIds).stream()
                .map(BoardRead::getPostId).collect(Collectors.toSet());
        Set<Long> ackedByMe = allIds.isEmpty() ? Set.of() : acks.findByUserIdAndPostIdIn(me.getId(), allIds).stream()
                .map(BoardAck::getPostId).collect(Collectors.toSet());

        List<Announcement> published = all.stream().filter(p -> !Boolean.TRUE.equals(p.getIsDraft())).toList();
        java.util.function.Predicate<Announcement> unread = p -> !readByMe.contains(p.getId());
        java.util.function.Predicate<Announcement> toConfirm = p -> live(p) && Boolean.TRUE.equals(p.getMustRead())
                && !ackedByMe.contains(p.getId());
        java.util.function.Predicate<Announcement> mine = p -> p.getCreatedBy() != null
                && Objects.equals(p.getCreatedBy().getId(), me.getId());

        List<User> everyone = activeEmployees();
        BoardAccess.Invites inv = access.load(currentCompany.id(), bs.list);
        Map<Long, Long> audience = new HashMap<>();
        for (Board b : bs.list) audience.put(b.getId(), everyone.stream().filter(u -> inv.sees(b, u)).count());

        Set<Long> pinned = pins.of(me.getId());
        List<Map<String, Object>> boardViews = new ArrayList<>();
        for (Board b : bs.list) {
            Map<String, Object> bv = BoardSetupService.view(b);
            List<Announcement> on = published.stream().filter(p -> bs.of(p) == b).toList();
            bv.put("postCount", on.size());
            bv.put("unread", on.stream().filter(unread).count());
            bv.put("canPost", canPost(b, manager));
            bv.put("audience", audience.get(b.getId()));
            bv.put("pinned", pinned.contains(b.getId()));
            boardViews.add(bv);
        }

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ALL", (long) published.size());
        counts.put("UNREAD", published.stream().filter(unread).count());
        counts.put("CONFIRM", published.stream().filter(toConfirm).count());
        counts.put("MINE", published.stream().filter(mine).count());
        counts.put("DRAFTS", all.stream().filter(p -> Boolean.TRUE.equals(p.getIsDraft())).count());

        String words = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Announcement> shown = (v.equals("DRAFTS") ? all.stream().filter(p -> Boolean.TRUE.equals(p.getIsDraft()))
                : published.stream().filter(switch (v) {
                    case "UNREAD" -> unread;
                    case "CONFIRM" -> toConfirm;
                    case "MINE" -> mine;
                    default -> (java.util.function.Predicate<Announcement>) p -> true;
                }))
                .filter(p -> boardId == null || (bs.of(p) != null && boardId.equals(bs.of(p).getId())))
                .filter(p -> words.isEmpty() || matches(p, words))
                .toList();
        int from = (int) Math.min((long) page * size, shown.size());
        List<Announcement> slice = shown.subList(from, Math.min(from + size, shown.size()));
        Stats stats = stats(slice.stream().map(Announcement::getId).toList(), me.getId());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("posts", slice.stream().map(p -> {
            Map<String, Object> pv = view(p, stats, bs.of(p), me, manager);
            pv.put("audience", audience.get(bs.of(p).getId()));
            return pv;
        }).toList());
        m.put("total", shown.size());
        m.put("page", page);
        m.put("hasMore", from + slice.size() < shown.size());
        m.put("counts", counts);
        m.put("boards", boardViews);
        m.put("canManage", manager);
        m.put("canPost", bs.list.stream().anyMatch(b -> canPost(b, manager)));
        m.put("drafts", counts.get("DRAFTS"));
        m.put("toConfirm", counts.get("CONFIRM"));
        m.put("reactions", REACTIONS);
        m.put("employees", everyone.size());
        return m;
    }

    /** Search: every word must be in the title, the text or the writer's name. */
    private static boolean matches(Announcement p, String words) {
        String hay = ((p.getTitle() == null ? "" : p.getTitle()) + "\n"
                + BoardHtml.text(p.getContent(), isHtml(p)) + "\n"
                + (p.getCreatedBy() == null || p.getCreatedBy().getFullName() == null ? "" : p.getCreatedBy().getFullName()))
                .toLowerCase(Locale.ROOT);
        for (String w : words.split("\\s+")) if (!w.isEmpty() && !hay.contains(w)) return false;
        return true;
    }

    /** One post with its comments. Opening it counts as reading it. */
    @Transactional
    public Map<String, Object> get(Long id) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        Announcement post = visible(id, bs, manager);
        reads.markRead(post.getId(), me.getId());
        Map<String, Object> m = view(post, stats(List.of(post.getId()), me.getId()), bs.of(post), me, manager);
        BoardAccess.Invites inv = access.load(currentCompany.id(), List.of(bs.of(post)));
        m.put("audience", activeEmployees().stream().filter(u -> inv.sees(bs.of(post), u)).count());
        m.put("comments", commentsOf(post.getId(), me));
        return m;
    }

    /** Who has read the post and who has not yet (managers only). */
    @Transactional(readOnly = true)
    public Map<String, Object> readers(Long id) {
        requireManage();
        Announcement post = own(id);
        List<BoardRead> list = reads.findByPostIdOrderByReadAtDesc(post.getId());
        Boards bs = boards(true);
        Board board = bs.of(post);
        BoardAccess.Invites inv = access.load(currentCompany.id(), List.of(board));
        // HR always sees; others only if the board is shown to them
        List<User> active = activeEmployees().stream()
                .filter(u -> inv.sees(board, u) || readIds(list).contains(u.getId()))
                .toList();
        Map<Long, User> byId = active.stream().collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
        Set<Long> readIds = new HashSet<>();
        List<Map<String, Object>> read = new ArrayList<>();
        for (BoardRead r : list) {
            User u = byId.get(r.getUserId());
            if (u == null) continue; // left the company
            readIds.add(u.getId());
            Map<String, Object> row = person(u);
            row.put("readAt", r.getReadAt());
            read.add(row);
        }
        List<Map<String, Object>> notRead = active.stream()
                .filter(u -> !readIds.contains(u.getId()))
                .map(BoardService::person)
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("read", read);
        out.put("notRead", notRead);
        out.put("mustRead", Boolean.TRUE.equals(post.getMustRead()));
        if (Boolean.TRUE.equals(post.getMustRead())) {
            Map<Long, User> audience = active.stream().collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
            List<Map<String, Object>> confirmed = new ArrayList<>();
            Set<Long> ackIds = new HashSet<>();
            for (BoardAck a : acks.findByPostIdOrderByAckedAtDesc(post.getId())) {
                User u = audience.get(a.getUserId());
                if (u == null) continue;
                ackIds.add(u.getId());
                Map<String, Object> row = person(u);
                row.put("ackedAt", a.getAckedAt());
                confirmed.add(row);
            }
            out.put("confirmed", confirmed);
            out.put("notConfirmed", active.stream().filter(u -> !ackIds.contains(u.getId())).map(BoardService::person).toList());
            out.put("remindedAt", post.getRemindedAt());
        }
        return out;
    }

    // ------------------------------------------------------------------ write

    @Transactional
    public Map<String, Object> addComment(Long postId, Map<String, Object> body) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        Announcement post = visible(postId, bs, manager);
        if (!live(post)) throw bad("This post is hidden or a draft; it cannot get comments.");
        if (!Boolean.TRUE.equals(bs.of(post).getAllowComments())) throw bad("Comments are off on this board.");
        String content = body == null || body.get("content") == null ? "" : String.valueOf(body.get("content")).trim();
        if (content.isEmpty()) throw bad("Write a comment first.");
        if (content.length() > MAX_COMMENT) throw bad("A comment can be at most " + MAX_COMMENT + " characters.");
        comments.save(BoardComment.builder()
                .postId(post.getId())
                .userId(me.getId())
                .content(content)
                .createdAt(LocalDateTime.now())
                .build());
        return Map.of("comments", commentsOf(post.getId(), me));
    }

    /** The author or a manager deletes a comment. */
    @Transactional
    public Map<String, Object> deleteComment(Long postId, Long commentId) {
        User me = currentCompany.user();
        Announcement post = visible(postId, boards(canManage()), canManage());
        BoardComment c = comments.findByIdAndPostId(commentId, post.getId())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Comment not found."));
        if (!Objects.equals(c.getUserId(), me.getId()) && !canManage()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only the writer or HR can delete this comment.");
        }
        comments.delete(c);
        return Map.of("comments", commentsOf(post.getId(), me));
    }

    /** Adds my reaction of this type, or takes it back if I had it. Returns the post's new counts. */
    @Transactional
    public Map<String, Object> toggleReaction(Long postId, String type) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        Announcement post = visible(postId, bs, manager);
        if (!Boolean.TRUE.equals(bs.of(post).getAllowReactions())) throw bad("Reactions are off on this board.");
        if (!live(post)) throw bad("This post is hidden or a draft.");
        String t = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!REACTIONS.contains(t)) throw bad("Unknown reaction. Use one of " + REACTIONS + ".");
        if (reactions.deleteOne(post.getId(), me.getId(), t) == 0) {
            reactions.insertIgnore(post.getId(), me.getId(), t);
        }
        Stats stats = stats(List.of(post.getId()), me.getId());
        return Map.of(
                "reactions", stats.reactions.getOrDefault(post.getId(), Map.of()),
                "myReactions", stats.mine.getOrDefault(post.getId(), List.of()));
    }

    /**
     * A new post on a board. HR can post on any board and set pinned / hidden; others only on boards that let
     * everyone post, and their posts are shown and not pinned.
     */
    @Transactional
    public Map<String, Object> createPost(Map<String, Object> body) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        Board board = postableBoard(body == null ? null : body.get("boardId"), bs, manager);
        Announcement a = Announcement.builder()
                .organization(currentCompany.organization())
                .createdBy(me)
                .boardId(board.getId())
                .title(title(body))
                .contentFormat(HTML.equalsIgnoreCase(String.valueOf(body.get("contentFormat"))) ? HTML : "TEXT")
                .isDraft(flag(body.get("isDraft")))
                .isPrivate(flag(body.get("isPrivate")))
                .attachments(announcements.cleanAttachments(attachments(body)))
                .isActive(!manager || !body.containsKey("isActive") || flag(body.get("isActive")))
                .isPinned(manager && flag(body.get("isPinned")))
                .mustRead(manager && flag(body.get("mustRead")))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        a.setContent(content(body, isHtml(a), Boolean.TRUE.equals(a.getIsDraft())));
        a = posts.save(a);
        int notified = 0;
        // notify unless told not to ({"notify": false}); not for drafts and private questions
        if (live(a) && !Boolean.TRUE.equals(a.getIsPrivate())
                && (!body.containsKey("notify") || flag(body.get("notify")))) {
            notified = announce(a, board, me);
        }
        Map<String, Object> v = view(a, stats(List.of(a.getId()), me.getId()), board, me, manager);
        v.put("notified", notified);
        return v;
    }

    /** The writer or HR changes a post. Only given fields change; attachments, when given, replace the old ones. */
    @Transactional
    public Map<String, Object> updatePost(Long id, Map<String, Object> body) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        Announcement a = editable(id, bs, me, manager);
        if (body == null) body = Map.of();
        if (body.containsKey("boardId")) {
            Board to = postableBoard(body.get("boardId"), bs, manager);
            a.setBoardId(to.getId());
        }
        boolean wasLive = live(a);
        if (body.containsKey("title")) a.setTitle(title(body));
        if (body.containsKey("contentFormat")) {
            a.setContentFormat(HTML.equalsIgnoreCase(String.valueOf(body.get("contentFormat"))) ? HTML : "TEXT");
        }
        if (body.containsKey("isDraft")) {
            boolean draft = flag(body.get("isDraft"));
            // a published post cannot go back to being a draft
            if (draft && !Boolean.TRUE.equals(a.getIsDraft())) throw bad("A published post cannot become a draft.");
            a.setIsDraft(draft);
        }
        if (body.containsKey("isPrivate")) a.setIsPrivate(flag(body.get("isPrivate")));
        if (body.containsKey("content")) a.setContent(content(body, isHtml(a), Boolean.TRUE.equals(a.getIsDraft())));
        else if (!Boolean.TRUE.equals(a.getIsDraft()) && isHtml(a) && BoardHtml.isEmpty(a.getContent())) {
            throw bad("Write the post.");
        }
        if (body.containsKey("attachments")) a.setAttachments(announcements.cleanAttachments(attachments(body)));
        if (manager && body.containsKey("isActive")) a.setIsActive(flag(body.get("isActive")));
        if (manager && body.containsKey("isPinned")) a.setIsPinned(flag(body.get("isPinned")));
        if (manager && body.containsKey("mustRead")) a.setMustRead(flag(body.get("mustRead")));
        a.setUpdatedAt(LocalDateTime.now());
        a = posts.save(a);
        int notified = 0;
        // a draft published or a hidden post shown is news for its readers (or when asked: {"notify": true})
        if (live(a) && !Boolean.TRUE.equals(a.getIsPrivate())
                && ((!wasLive && (!body.containsKey("notify") || flag(body.get("notify")))) || flag(body.get("notify")))) {
            notified = announce(a, bs.of(a), me);
        }
        Map<String, Object> v = view(a, stats(List.of(a.getId()), me.getId()), bs.of(a), me, manager);
        v.put("notified", notified);
        return v;
    }

    @Transactional
    public void deletePost(Long id) {
        User me = currentCompany.user();
        boolean manager = canManage();
        posts.delete(editable(id, boards(manager), me, manager));
    }

    /** Pin a board I can see to the top of my own list, or unpin it. */
    @Transactional
    public Map<String, Object> pin(Long boardId, boolean pinned) {
        User me = currentCompany.user();
        boolean ok = boards(canManage()).list.stream().anyMatch(b -> b.getId().equals(boardId));
        if (!ok) throw new AuthException(HttpStatus.NOT_FOUND, "Board not found.");
        pins.set(boardId, me.getId(), pinned);
        return Map.of("pinned", pinned);
    }

    /** "I have read this" on a must-read post. Also counts as reading it. */
    @Transactional
    public Map<String, Object> ack(Long id) {
        User me = currentCompany.user();
        boolean manager = canManage();
        Announcement p = visible(id, boards(manager), manager);
        if (!Boolean.TRUE.equals(p.getMustRead())) throw bad("This post does not ask for a confirmation.");
        if (!live(p)) throw bad("This post is not published.");
        reads.markRead(p.getId(), me.getId());
        acks.ack(p.getId(), me.getId());
        Stats s = stats(List.of(p.getId()), me.getId());
        return Map.of("acked", true, "ackCount", s.acks.getOrDefault(p.getId(), 0L));
    }

    /** HR reminds everyone who can see a must-read post and has not confirmed it yet; at most once an hour. */
    @Transactional
    public Map<String, Object> remind(Long id) {
        requireManage();
        User me = currentCompany.user();
        Boards bs = boards(true);
        Announcement p = own(id);
        Board b = bs.of(p);
        if (b == null) throw notFound();
        if (!Boolean.TRUE.equals(p.getMustRead())) throw bad("Only must-read posts can be reminded.");
        if (!Boolean.TRUE.equals(p.getIsActive()) || !Boolean.TRUE.equals(b.getActive())) {
            throw bad("Show the post and its board first.");
        }
        if (p.getRemindedAt() != null && p.getRemindedAt().isAfter(LocalDateTime.now().minusHours(1))) {
            throw bad("A reminder was sent at " + p.getRemindedAt().toLocalTime().withNano(0).withSecond(0)
                    + ". You can remind again an hour later.");
        }
        Set<Long> done = new HashSet<>();
        acks.findByPostIdOrderByAckedAtDesc(p.getId()).forEach(a -> done.add(a.getUserId()));
        List<User> left = audience(b).stream()
                .filter(u -> !done.contains(u.getId()) && !u.getId().equals(me.getId()))
                .toList();
        if (left.isEmpty()) throw bad("Everyone who can see this post has confirmed it.");
        int sent = notifier.send(BoardNotifier.REMINDER, p.getId(), me, left,
                "Reminder: please read \"" + p.getTitle() + "\"",
                "Open the post on " + b.getName() + " and press \"I have read this\".");
        p.setRemindedAt(LocalDateTime.now());
        posts.save(p);
        return Map.of("sent", sent, "remindedAt", p.getRemindedAt());
    }

    /** Marks every post I can see as read. Returns how many were new. */
    @Transactional
    public Map<String, Object> readAll() {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        List<Announcement> mine = posts.findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(currentCompany.organization())
                .stream().filter(p -> live(p) && canSee(p, bs, me, manager)).toList();
        int n = 0;
        for (Announcement p : mine) n += reads.markRead(p.getId(), me.getId());
        return Map.of("marked", n);
    }

    /** For the sidebar badge: shown posts I have not opened, and must-read posts I have not confirmed. */
    @Transactional(readOnly = true)
    public Map<String, Long> myCounts() {
        User me = currentCompany.user();
        boolean manager = canManage();
        Boards bs = boards(manager);
        List<Long> ids = new ArrayList<>();
        List<Long> must = new ArrayList<>();
        for (Announcement p : posts.findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(currentCompany.organization())) {
            if (!live(p) || !canSee(p, bs, me, manager)) continue;
            ids.add(p.getId());
            if (Boolean.TRUE.equals(p.getMustRead())) must.add(p.getId());
        }
        if (ids.isEmpty()) return Map.of("unread", 0L, "toConfirm", 0L);
        long read = reads.findByUserIdAndPostIdIn(me.getId(), ids).size();
        long confirmed = must.isEmpty() ? 0 : acks.findByUserIdAndPostIdIn(me.getId(), must).size();
        return Map.of("unread", Math.max(0, ids.size() - read), "toConfirm", Math.max(0, must.size() - confirmed));
    }

    /** Tells everyone who can see the board about a new (or newly shown) post, except its writer. */
    private int announce(Announcement a, Board board, User me) {
        if (board == null || !Boolean.TRUE.equals(board.getActive())) return 0;
        List<User> to = audience(board).stream().filter(u -> !u.getId().equals(me.getId())).toList();
        boolean must = Boolean.TRUE.equals(a.getMustRead());
        String title = (must ? "Must read: " : board.getName() + ": ") + a.getTitle();
        return notifier.send(must ? BoardNotifier.MUST_READ : BoardNotifier.POST, a.getId(), me, to, title,
                BoardHtml.text(a.getContent(), isHtml(a)));
    }

    /** Active employees who can see the board (HR always can, but only counts here when invited too). */
    private List<User> audience(Board b) {
        BoardAccess.Invites inv = access.load(currentCompany.id(), List.of(b));
        return activeEmployees().stream().filter(u -> inv.sees(b, u)).toList();
    }

    // ------------------------------------------------------------------ helpers

    /** The boards of my company I can see, in order. A post without a board belongs to the first one. */
    private record Boards(List<Board> list, Map<Long, Board> byId) {
        Board of(Announcement p) {
            Board b = p.getBoardId() == null ? null : byId.get(p.getBoardId());
            if (b != null) return b;
            // posts from before boards, or from /admin/announcements without a board
            return p.getBoardId() == null && !list.isEmpty() ? list.get(0) : null;
        }
    }

    private Boards boards(boolean manager) {
        List<Board> all = boards.findByOrgIdOrderBySortOrderAscIdAsc(currentCompany.id());
        List<Board> list;
        if (manager) {
            list = all;
        } else {
            User me = currentCompany.user();
            BoardAccess.Invites inv = access.load(currentCompany.id(), all);
            list = all.stream().filter(b -> inv.sees(b, me)).toList();
        }
        Map<Long, Board> byId = new HashMap<>();
        list.forEach(b -> byId.put(b.getId(), b));
        return new Boards(list, byId);
    }

    private static boolean canPost(Board b, boolean manager) {
        return manager || (Boolean.TRUE.equals(b.getActive()) && Board.POST_EVERYONE.equals(b.getWhoCanPost()));
    }

    private static boolean canEdit(Announcement p, User me, boolean manager) {
        return manager || (p.getCreatedBy() != null && Objects.equals(p.getCreatedBy().getId(), me.getId()));
    }

    private Board postableBoard(Object id, Boards bs, boolean manager) {
        if (id == null || String.valueOf(id).isBlank()) {
            throw bad(bs.list.isEmpty() ? "There is no board yet. HR adds boards under Settings." : "Choose a board.");
        }
        Board b;
        try {
            b = bs.byId.get(Long.valueOf(String.valueOf(id)));
        } catch (NumberFormatException e) {
            b = null;
        }
        if (b == null) throw new AuthException(HttpStatus.NOT_FOUND, "Board not found.");
        if (!canPost(b, manager)) throw new AuthException(HttpStatus.FORBIDDEN, "Only HR can post on this board.");
        return b;
    }

    private Announcement editable(Long id, Boards bs, User me, boolean manager) {
        Announcement a = visible(id, bs, manager);
        if (!canEdit(a, me, manager)) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only the writer or HR can change this post.");
        }
        return a;
    }

    private static String title(Map<String, Object> body) {
        String t = body == null || body.get("title") == null ? "" : String.valueOf(body.get("title")).trim();
        if (t.isEmpty()) throw bad("Write a title.");
        if (t.length() > MAX_TITLE) throw bad("The title can be at most " + MAX_TITLE + " characters.");
        return t;
    }

    /** The post's content; formatted content is cleaned (see BoardHtml). A draft may still be empty. */
    private static String content(Map<String, Object> body, boolean html, boolean draft) {
        String c = body == null || body.get("content") == null ? "" : String.valueOf(body.get("content")).trim();
        if (c.length() > MAX_CONTENT) throw bad("The post is too long.");
        if (html) c = BoardHtml.clean(c);
        boolean empty = html ? BoardHtml.isEmpty(c) : c.isEmpty();
        if (empty && !draft) throw bad("Write the post.");
        return c;
    }

    private static List<String> attachments(Map<String, Object> body) {
        Object o = body == null ? null : body.get("attachments");
        if (o == null) return List.of();
        if (!(o instanceof List<?> l)) throw bad("attachments must be a list of file names.");
        return l.stream().map(x -> x == null ? null : String.valueOf(x)).toList();
    }

    private static boolean flag(Object o) {
        return o instanceof Boolean b ? b : o != null && "true".equalsIgnoreCase(String.valueOf(o).trim());
    }

    /** Counts for a set of posts, and what the signed-in user did on them. */
    private record Stats(Map<Long, Long> comments, Map<Long, Map<String, Long>> reactions,
                         Map<Long, List<String>> mine, Map<Long, Long> reads, Set<Long> readByMe,
                         Map<Long, Long> acks, Set<Long> ackedByMe) {
    }

    private Stats stats(List<Long> ids, Long me) {
        if (ids.isEmpty()) return new Stats(Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of());
        Map<Long, Long> c = new HashMap<>();
        for (Object[] r : comments.countByPost(ids)) c.put((Long) r[0], (Long) r[1]);
        Map<Long, Map<String, Long>> rx = new HashMap<>();
        for (Object[] r : reactions.countByPostAndType(ids)) {
            rx.computeIfAbsent((Long) r[0], k -> new LinkedHashMap<>()).put((String) r[1], (Long) r[2]);
        }
        Map<Long, List<String>> mine = new HashMap<>();
        for (BoardReaction r : reactions.findByUserIdAndPostIdIn(me, ids)) {
            mine.computeIfAbsent(r.getPostId(), k -> new ArrayList<>()).add(r.getType());
        }
        Map<Long, Long> rd = new HashMap<>();
        for (Object[] r : reads.countByPost(ids)) rd.put((Long) r[0], (Long) r[1]);
        Set<Long> readByMe = reads.findByUserIdAndPostIdIn(me, ids).stream()
                .map(BoardRead::getPostId).collect(Collectors.toSet());
        Map<Long, Long> ak = new HashMap<>();
        for (Object[] r : acks.countByPost(ids)) ak.put((Long) r[0], (Long) r[1]);
        Set<Long> ackedByMe = acks.findByUserIdAndPostIdIn(me, ids).stream()
                .map(BoardAck::getPostId).collect(Collectors.toSet());
        return new Stats(c, rx, mine, rd, readByMe, ak, ackedByMe);
    }

    private Map<String, Object> view(Announcement p, Stats s, Board board, User me, boolean manager) {
        AnnouncementResponseDto d = announcements.convertToDto(p);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("title", d.getTitle());
        m.put("content", d.getContent());
        m.put("contentFormat", isHtml(p) ? HTML : "TEXT");
        m.put("html", BoardHtml.html(p.getContent(), isHtml(p)));
        m.put("text", BoardHtml.text(p.getContent(), isHtml(p)));
        m.put("isDraft", Boolean.TRUE.equals(p.getIsDraft()));
        m.put("isPrivate", Boolean.TRUE.equals(p.getIsPrivate()));
        m.put("isMine", p.getCreatedBy() != null && Objects.equals(p.getCreatedBy().getId(), me.getId()));
        m.put("boardId", board == null ? null : board.getId());
        m.put("boardName", board == null ? null : board.getName());
        m.put("boardColor", board == null ? null : board.getColor());
        m.put("allowComments", board != null && Boolean.TRUE.equals(board.getAllowComments()));
        m.put("allowReactions", board != null && Boolean.TRUE.equals(board.getAllowReactions()));
        m.put("canEdit", canEdit(p, me, manager));
        m.put("isPinned", d.getIsPinned());
        m.put("isActive", d.getIsActive());
        m.put("attachmentsFileUrl", d.getAttachmentsFileUrl());
        m.put("attachmentsImageUrl", d.getAttachmentsImageUrl());
        m.put("createdBy", d.getCreatedBy());
        m.put("createdAt", d.getCreatedAt());
        m.put("updatedAt", d.getUpdatedAt());
        m.put("commentCount", s.comments.getOrDefault(p.getId(), 0L));
        m.put("reactions", s.reactions.getOrDefault(p.getId(), Map.of()));
        m.put("myReactions", s.mine.getOrDefault(p.getId(), List.of()));
        m.put("readCount", s.reads.getOrDefault(p.getId(), 0L));
        m.put("read", s.readByMe.contains(p.getId()));
        boolean mustRead = Boolean.TRUE.equals(p.getMustRead());
        m.put("mustRead", mustRead);
        m.put("acked", mustRead && s.ackedByMe.contains(p.getId()));
        m.put("ackCount", s.acks.getOrDefault(p.getId(), 0L));
        if (manager) m.put("remindedAt", p.getRemindedAt());
        return m;
    }

    private List<Map<String, Object>> commentsOf(Long postId, User me) {
        List<BoardComment> list = comments.findByPostIdOrderByCreatedAtAsc(postId);
        Set<Long> authorIds = list.stream().map(BoardComment::getUserId).collect(Collectors.toSet());
        String orgId = currentCompany.id();
        Map<Long, User> authors = users.findAllById(authorIds).stream()
                .filter(u -> u.getOrganization() != null && orgId.equals(u.getOrganization().getId()))
                .collect(Collectors.toMap(User::getId, Function.identity()));
        boolean manager = canManage();
        List<Map<String, Object>> out = new ArrayList<>();
        for (BoardComment c : list) {
            User u = authors.get(c.getUserId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("content", c.getContent());
            m.put("createdAt", c.getCreatedAt());
            m.put("userId", c.getUserId());
            m.put("name", u != null ? u.getFullName() : "");
            boolean mine = Objects.equals(c.getUserId(), me.getId());
            m.put("mine", mine);
            m.put("canDelete", mine || manager);
            out.add(m);
        }
        return out;
    }

    private static Map<String, Object> person(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getId());
        m.put("name", u.getFullName());
        m.put("department", u.getDepartment() != null ? u.getDepartment().getName() : null);
        return m;
    }

    private List<User> activeEmployees() {
        return users.findByOrganizationIdAndActiveStatus(currentCompany.id());
    }

    /** A post of my company, hidden or not. */
    private Announcement own(Long id) {
        return posts.findByIdAndOrganization(id, currentCompany.organization())
                .orElseThrow(BoardService::notFound);
    }

    /** A post of my company that I may see: on a board I see, and hidden posts only for managers. */
    private Announcement visible(Long id, Boards bs, boolean manager) {
        Announcement p = own(id);
        if (!canSee(p, bs, currentCompany.user(), manager)) throw notFound();
        return p;
    }

    /**
     * Whether I may see a post: it is on a board I see; a draft only for its writer; a private question for its
     * writer and HR; a hidden post for HR.
     */
    private static boolean canSee(Announcement p, Boards bs, User me, boolean manager) {
        if (bs.of(p) == null) return false;
        boolean mine = p.getCreatedBy() != null && Objects.equals(p.getCreatedBy().getId(), me.getId());
        if (Boolean.TRUE.equals(p.getIsDraft())) return mine;
        if (Boolean.TRUE.equals(p.getIsPrivate()) && !mine && !manager) return false;
        return Boolean.TRUE.equals(p.getIsActive()) || manager;
    }

    /** Published and shown: what counts for unread, must-read and notifications. */
    private static boolean live(Announcement p) {
        return Boolean.TRUE.equals(p.getIsActive()) && !Boolean.TRUE.equals(p.getIsDraft());
    }

    private static boolean isHtml(Announcement p) {
        return HTML.equals(p.getContentFormat());
    }

    private static Set<Long> readIds(List<BoardRead> list) {
        Set<Long> s = new HashSet<>();
        list.forEach(r -> s.add(r.getUserId()));
        return s;
    }

    private boolean canManage() {
        // has() checks without throwing, so a read's transaction is not marked rollback-only
        return roleService.has(PERM_BOARD);
    }

    private void requireManage() {
        if (!canManage()) throw new AuthException(HttpStatus.FORBIDDEN, "Only HR can see who has read a post.");
    }

    private static AuthException bad(String message) {
        return new AuthException(HttpStatus.BAD_REQUEST, message);
    }

    private static AuthException notFound() {
        return new AuthException(HttpStatus.NOT_FOUND, "Post not found.");
    }
}
