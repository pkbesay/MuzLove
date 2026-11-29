package com.muzlove.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TrackRepository extends JpaRepository<Track, Long> {

    /** Shared catalog plus the account's own uploads, newest first. */
    @Query(
        value = "select t from Track t where t.deletedAt is null "
              + "and (t.owner is null or t.owner.id = :userId) "
              + "order by t.createdAt desc, t.id desc",
        countQuery = "select count(t) from Track t where t.deletedAt is null "
                   + "and (t.owner is null or t.owner.id = :userId)"
    )
    Page<Track> findVisible(@Param("userId") Long userId, Pageable pageable);

    /** One track, only if the account may see it. */
    @Query(
        "select t from Track t where t.id = :id and t.deletedAt is null "
      + "and (t.owner is null or t.owner.id = :userId)"
    )
    Optional<Track> findVisibleById(
            @Param("id") Long id,
            @Param("userId") Long userId
    );

    /** Duplicate check before saving an upload. */
    boolean existsByOwnerIdAndSha256(Long ownerId, String sha256);
}
