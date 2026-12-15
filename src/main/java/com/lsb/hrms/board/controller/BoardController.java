package com.lsb.hrms.board.controller;

import com.lsb.hrms.board.service.BoardService;
import com.lsb.hrms.board.service.BoardSetupService;
import com.lsb.hrms.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * The company's boards for everyone signed in: read posts, post where a board allows it, comment and react.
 * Boards themselves are created, changed, ordered and deleted by HR (the "board.manage" permission).
 */
@RestController
@RequestMapping("/v1/board")
@RequiredArgsConstructor
@Tag(name = "Board")
public class BoardController {

    private final BoardService board;
    private final BoardSetupService setup;

    @GetMapping
    @Operation(summary = "Boards and one page of posts: { boards, posts, total, hasMore, counts, canManage, canPost, reactions, employees }",
            description = "boards: the ones I can see, in order, each with postCount, unread and canPost. Posts pinned first, "
                    + "then newest; each has boardId, boardName, canEdit, commentCount, reactions {TYPE: n}, myReactions, "
                    + "readCount and read (by me). boardId: only that board's posts. Hidden boards and posts: HR only.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(@RequestParam(required = false) Long boardId,
                                                                 @RequestParam(required = false) String view,
                                                                 @RequestParam(required = false) String q,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return ok(board.list(boardId, view, q, page, size), "OK");
    }

    // ---------------------------------------------------------------- posts

    @PostMapping("/posts")
    @Operation(summary = "Post on a board: { boardId, title, content, attachments?: [file names], isPinned?, isActive?, mustRead?, notify? }",
            description = "HR can post on any board and set isPinned / isActive / mustRead; others only where the board lets everyone "
                    + "post. Everyone who can see the board is notified (bell and phone) unless notify is false. Returns the post and notified.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPost(@RequestBody Map<String, Object> body) {
        return ok(board.createPost(body), "Posted.");
    }

    @PutMapping("/posts/{id}")
    @Operation(summary = "Change a post (its writer or HR). Only given fields change.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updatePost(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(board.updatePost(id, body), "Post saved.");
    }

    @DeleteMapping("/posts/{id}")
    @Operation(summary = "Delete a post (its writer or HR)")
    public ResponseEntity<ApiResponse<Void>> deletePost(@PathVariable Long id) {
        board.deletePost(id);
        return ok(null, "Post deleted.");
    }

    // ---------------------------------------------------------------- boards (HR)

    @GetMapping("/boards")
    @Operation(summary = "All boards of the company with their settings and post counts (HR)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> boards() {
        return ok(setup.list(), "OK");
    }

    @GetMapping("/boards/people")
    @Operation(summary = "Departments and active people to invite to a private board (HR): { departments: [{id, name, parentId}], users: [{id, name, department}] }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> people() {
        return ok(setup.people(), "OK");
    }

    @PostMapping("/boards")
    @Operation(summary = "Add a board (HR): { name, description?, color? (#RRGGBB), active?, visibility? (PUBLIC | PRIVATE), "
            + "departmentIds?, userIds? (who is invited to a private board), whoCanPost? (MANAGERS | EVERYONE), allowComments?, allowReactions? }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBoard(@RequestBody Map<String, Object> body) {
        return ok(setup.create(body), "Board added.");
    }

    @PutMapping("/boards/order")
    @Operation(summary = "Order the boards (HR): { ids: [first, second, ...] }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> orderBoards(@RequestBody Map<String, Object> body) {
        return ok(setup.reorder(body), "Order saved.");
    }

    @PutMapping("/boards/{id}")
    @Operation(summary = "Change a board's name or settings (HR). Only given fields change.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateBoard(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(setup.update(id, body), "Board saved.");
    }

    @DeleteMapping("/boards/{id}")
    @Operation(summary = "Delete a board (HR). If it has posts, moveTo names the board that gets them.")
    public ResponseEntity<ApiResponse<Void>> deleteBoard(@PathVariable Long id, @RequestParam(required = false) Long moveTo) {
        setup.delete(id, moveTo);
        return ok(null, "Board deleted.");
    }

    @GetMapping("/{id}")
    @Operation(summary = "One post with its comments; marks it read for me")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(@PathVariable Long id) {
        return ok(board.get(id), "OK");
    }

    @GetMapping("/{id}/readers")
    @Operation(summary = "Who has read the post and who has not (HR): { read: [{userId, name, department, readAt}], notRead }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> readers(@PathVariable Long id) {
        return ok(board.readers(id), "OK");
    }

    @PutMapping("/boards/{id}/pin")
    @Operation(summary = "Pin a board to the top of my list, or unpin it: body { pinned }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> pin(@PathVariable Long id,
                                                                @RequestBody Map<String, Object> body) {
        boolean pinned = body != null && Boolean.parseBoolean(String.valueOf(body.get("pinned")));
        return ok(board.pin(id, pinned), pinned ? "Board pinned." : "Board unpinned.");
    }

    @PutMapping("/{id}/ack")
    @Operation(summary = "\"I have read this\" on a must-read post: { acked, ackCount }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ack(@PathVariable Long id) {
        return ok(board.ack(id), "Thank you for confirming.");
    }

    @PostMapping("/{id}/remind")
    @Operation(summary = "Remind everyone who has not confirmed a must-read post (HR; at most once an hour): { sent, remindedAt }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> remind(@PathVariable Long id) {
        return ok(board.remind(id), "Reminder sent.");
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark every post I can see as read: { marked }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> readAll() {
        return ok(board.readAll(), "All marked as read.");
    }

    @GetMapping("/me/counts")
    @Operation(summary = "My board numbers: { unread, toConfirm }")
    public ResponseEntity<ApiResponse<Map<String, Long>>> myCounts() {
        return ok(board.myCounts(), "OK");
    }

    @PostMapping("/{id}/comments")
    @Operation(summary = "Comment on a post: { content }. Returns the post's comments.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> comment(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(board.addComment(id, body), "Comment added.");
    }

    @DeleteMapping("/{id}/comments/{commentId}")
    @Operation(summary = "Delete a comment (its writer or HR). Returns the post's comments.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteComment(@PathVariable Long id, @PathVariable Long commentId) {
        return ok(board.deleteComment(id, commentId), "Comment deleted.");
    }

    @PutMapping("/{id}/reactions/{type}")
    @Operation(summary = "Add or take back my reaction (LIKE, LOVE, CELEBRATE, THANKS, WOW): { reactions, myReactions }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> react(@PathVariable Long id, @PathVariable String type) {
        return ok(board.toggleReaction(id, type), "OK");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String message) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
