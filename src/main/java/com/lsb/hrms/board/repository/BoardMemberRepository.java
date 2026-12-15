package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.BoardMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BoardMemberRepository extends JpaRepository<BoardMember, Long> {

    List<BoardMember> findByBoardIdIn(Collection<Long> boardIds);

    @Modifying
    @Query("delete from BoardMember m where m.boardId = :boardId")
    void deleteByBoardId(@Param("boardId") Long boardId);
}
