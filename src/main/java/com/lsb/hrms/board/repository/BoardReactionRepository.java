package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.BoardReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BoardReactionRepository extends JpaRepository<BoardReaction, Long> {

    /** [postId, type, count]. */
    @Query("SELECT r.postId, r.type, COUNT(r) FROM BoardReaction r WHERE r.postId IN :ids GROUP BY r.postId, r.type")
    List<Object[]> countByPostAndType(@Param("ids") Collection<Long> ids);

    List<BoardReaction> findByUserIdAndPostIdIn(Long userId, Collection<Long> postIds);

    @Modifying
    @Query("DELETE FROM BoardReaction r WHERE r.postId = :postId AND r.userId = :userId AND r.type = :type")
    int deleteOne(@Param("postId") Long postId, @Param("userId") Long userId, @Param("type") String type);

    /** Adds the reaction; a second click arriving at the same time is ignored instead of failing. */
    @Modifying
    @Query(value = "INSERT INTO board_reactions (post_id, user_id, type, created_at) VALUES (:postId, :userId, :type, now()) "
            + "ON CONFLICT (post_id, user_id, type) DO NOTHING", nativeQuery = true)
    int insertIgnore(@Param("postId") Long postId, @Param("userId") Long userId, @Param("type") String type);
}
