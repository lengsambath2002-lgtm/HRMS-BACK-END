package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.BoardRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BoardReadRepository extends JpaRepository<BoardRead, Long> {

    /** [postId, count]. */
    @Query("SELECT r.postId, COUNT(r) FROM BoardRead r WHERE r.postId IN :ids GROUP BY r.postId")
    List<Object[]> countByPost(@Param("ids") Collection<Long> ids);

    List<BoardRead> findByUserIdAndPostIdIn(Long userId, Collection<Long> postIds);

    List<BoardRead> findByPostIdOrderByReadAtDesc(Long postId);

    /** Records the first read only; opening the post again changes nothing. */
    @Modifying
    @Query(value = "INSERT INTO board_reads (post_id, user_id, read_at) VALUES (:postId, :userId, now()) "
            + "ON CONFLICT (post_id, user_id) DO NOTHING", nativeQuery = true)
    int markRead(@Param("postId") Long postId, @Param("userId") Long userId);
}
