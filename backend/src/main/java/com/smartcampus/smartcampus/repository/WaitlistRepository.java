package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.WaitlistEntry;
import com.smartcampus.smartcampus.entity.WaitlistStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * D2 — Accès aux inscriptions sur liste d'attente.
 */
public interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

    /** Inscriptions ACTIVES sur la salle qui chevauchent le créneau, dans l'ordre d'inscription. */
    @Query("""
        SELECT w FROM WaitlistEntry w
        JOIN FETCH w.user u
        JOIN FETCH u.role
        WHERE w.room.id = :roomId
          AND w.status = com.smartcampus.smartcampus.entity.WaitlistStatus.ACTIVE
          AND w.startTime < :endTime
          AND w.endTime   > :startTime
        ORDER BY w.createdAt ASC, w.id ASC
        """)
    List<WaitlistEntry> findActiveOverlapping(@Param("roomId") Long roomId,
                                              @Param("startTime") LocalDateTime startTime,
                                              @Param("endTime") LocalDateTime endTime);

    /** Inscriptions ACTIVES d'une salle (annulation quand la salle devient indisponible). */
    @Query("""
        SELECT w FROM WaitlistEntry w
        JOIN FETCH w.user
        WHERE w.room.id = :roomId
          AND w.status = com.smartcampus.smartcampus.entity.WaitlistStatus.ACTIVE
        """)
    List<WaitlistEntry> findActiveByRoom(@Param("roomId") Long roomId);

    /** Inscriptions ACTIVES dont le créneau a commencé : à expirer. */
    @Query("""
        SELECT w FROM WaitlistEntry w
        WHERE w.status = com.smartcampus.smartcampus.entity.WaitlistStatus.ACTIVE
          AND w.startTime <= :now
        """)
    List<WaitlistEntry> findActiveStartedBefore(@Param("now") LocalDateTime now);

    /** Doublon : même utilisateur, même salle, même créneau exact, toujours ACTIVE. */
    boolean existsByUserIdAndRoomIdAndStartTimeAndEndTimeAndStatus(
            Long userId, Long roomId, LocalDateTime startTime, LocalDateTime endTime,
            WaitlistStatus status);

    /** Inscriptions de l'utilisateur, les plus récentes d'abord. */
    @Query(
        value = """
            SELECT w FROM WaitlistEntry w
            JOIN FETCH w.room r
            JOIN FETCH r.building
            WHERE w.user.email = :email
            ORDER BY w.startTime DESC
            """,
        countQuery = "SELECT COUNT(w) FROM WaitlistEntry w WHERE w.user.email = :email"
    )
    Page<WaitlistEntry> findByUserEmail(@Param("email") String email, Pageable pageable);

    /** Sprint 4 — ADMIN — Inscriptions ACTIVES d'un utilisateur. */
    @Query("""
        SELECT w FROM WaitlistEntry w
        WHERE w.user.id = :userId
          AND w.status = com.smartcampus.smartcampus.entity.WaitlistStatus.ACTIVE
        """)
    List<WaitlistEntry> findActiveByUser(@Param("userId") Long userId);
}
