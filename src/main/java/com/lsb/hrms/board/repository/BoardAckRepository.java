package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.BoardAck;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BoardAckRepository extends JpaRepository<BoardAck, Long> {

    /** [postId, count]. */
    @Query("SELECT a.postId, COUNT(a) FROM BoardAck a WHERE a.postId IN :ids GROUP BY a.postId")
    List<Object[]> countByPost(@Param("ids") Collection<Long> ids);

    List<BoardAck> findByUserIdAndPostIdIn(Long userId, Collection<Long> postIds);

    List<BoardAck> findByPostIdOrderByAckedAtDesc(Long postId);

    /** Confirming twice changes nothing. */
    @Modifying
    @Query(value = "INSERT INTO board_acks (post_id, user_id, acked_at) VALUES (:postId, :userId, now()) "
            + "ON CONFLICT (post_id, user_id) DO NOTHING", nativeQuery = true)
    int ack(@Param("postId") Long postId, @Param("userId") Long userId);
}
