package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.BoardComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BoardCommentRepository extends JpaRepository<BoardComment, Long> {

    List<BoardComment> findByPostIdOrderByCreatedAtAsc(Long postId);

    Optional<BoardComment> findByIdAndPostId(Long id, Long postId);

    /** [postId, count] for each post that has comments. */
    @Query("SELECT c.postId, COUNT(c) FROM BoardComment c WHERE c.postId IN :ids GROUP BY c.postId")
    List<Object[]> countByPost(@Param("ids") Collection<Long> ids);
}
