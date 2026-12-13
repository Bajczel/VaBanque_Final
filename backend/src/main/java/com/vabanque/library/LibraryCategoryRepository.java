package com.vabanque.library;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface LibraryCategoryRepository extends JpaRepository<LibraryCategory, UUID> {

    /** All hosts' categories; {@code pattern} is already lower-case and wrapped in %…%. */
    @Query("""
            select c from LibraryCategory c
            where lower(c.title) like :pattern escape '\\'
               or lower(coalesce(c.description, '')) like :pattern escape '\\'
            order by c.updatedAt desc
            """)
    List<LibraryCategory> search(@Param("pattern") String pattern, Pageable page);

    List<LibraryCategory> findAllByTitle(String title);

    boolean existsByOwnerIdAndTitle(UUID ownerId, String title);

    /** Categories from before host accounts go to {@code ownerId}. */
    @Modifying
    @Query("update LibraryCategory c set c.ownerId = :ownerId where c.ownerId is null")
    int adoptOwnerless(@Param("ownerId") UUID ownerId);
}
