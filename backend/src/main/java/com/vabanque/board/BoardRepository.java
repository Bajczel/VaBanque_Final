package com.vabanque.board;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BoardRepository extends JpaRepository<Board, UUID> {

    List<Board> findAllByOrderByUpdatedAtDesc();

    List<Board> findAllByTitle(String title);

    boolean existsByOwnerIdAndTitle(UUID ownerId, String title);

    /** Boards from before host accounts go to {@code ownerId}. */
    @Modifying
    @Query("update Board b set b.ownerId = :ownerId where b.ownerId is null")
    int adoptOwnerless(@Param("ownerId") UUID ownerId);
}
