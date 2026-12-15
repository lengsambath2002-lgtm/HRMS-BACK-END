package com.lsb.hrms.board.repository;

import com.lsb.hrms.board.model.Board;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BoardRepository extends JpaRepository<Board, Long> {

    List<Board> findByOrgIdOrderBySortOrderAscIdAsc(String orgId);

    Optional<Board> findByIdAndOrgId(Long id, String orgId);

    boolean existsByOrgIdAndNameIgnoreCase(String orgId, String name);

    boolean existsByOrgIdAndNameIgnoreCaseAndIdNot(String orgId, String name, Long id);

    /** Posts per board: [boardId, count]. Posts without a board are counted under null. */
    @Query("select a.boardId, count(a) from Announcement a where a.organization.id = :orgId group by a.boardId")
    List<Object[]> countPosts(@Param("orgId") String orgId);

    @Modifying
    @Query("update Announcement a set a.boardId = :to where a.boardId = :from and a.organization.id = :orgId")
    int movePosts(@Param("orgId") String orgId, @Param("from") Long from, @Param("to") Long to);
}
