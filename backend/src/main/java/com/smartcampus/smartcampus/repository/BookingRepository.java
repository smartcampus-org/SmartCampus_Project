package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.Booking;
import com.smartcampus.smartcampus.entity.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * SC-124 — Accès aux données des réservations.
 */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Retourne toutes les réservations d'un utilisateur (par email), triées par date de début décroissante.
     * JOIN FETCH room et building pour éviter les requêtes N+1.
     * countQuery séparée obligatoire car Spring Data ne peut pas dériver le COUNT d'une requête avec JOIN FETCH.
     */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.user.email = :email
            ORDER BY b.startTime DESC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            WHERE b.user.email = :email
            """
    )
    Page<Booking> findByUserEmail(@Param("email") String email, Pageable pageable);

    /**
     * Retourne les réservations d'un utilisateur filtrées par statut.
     * countQuery séparée obligatoire (même raison que ci-dessus).
     */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.user.email = :email
              AND b.status = :status
            ORDER BY b.startTime DESC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            WHERE b.user.email = :email
              AND b.status = :status
            """
    )
    Page<Booking> findByUserEmailAndStatus(
            @Param("email") String email,
            @Param("status") BookingStatus status,
            Pageable pageable);

    /**
     * SC-127 — Détecte un chevauchement de créneaux sur une salle donnée.
     * <p>
     * Règles exactes de SC-127 :
     * <ul>
     *   <li>Vérifie les réservations EN_ATTENTE <strong>et</strong> CONFIRMEE uniquement</li>
     *   <li>Les réservations ANNULEE sont <strong>ignorées</strong></li>
     *   <li>Algorithme de chevauchement : début_nouveau &lt; fin_existante
     *       <strong>ET</strong> fin_nouveau &gt; début_existante</li>
     * </ul>
     *
     * @param roomId    identifiant de la salle
     * @param startTime début du nouveau créneau
     * @param endTime   fin du nouveau créneau
     * @param excludeId identifiant de réservation à exclure (null pour une création)
     */
    @Query("""
        SELECT COUNT(b) > 0 FROM Booking b
        WHERE b.room.id = :roomId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND (:excludeId IS NULL OR b.id <> :excludeId)
          AND b.startTime < :endTime
          AND b.endTime   > :startTime
        """)
    boolean existsConflict(
            @Param("roomId")    Long roomId,
            @Param("startTime") java.time.LocalDateTime startTime,
            @Param("endTime")   java.time.LocalDateTime endTime,
            @Param("excludeId") Long excludeId);

    /**
     * SC-123 — Scheduler : réservations CONFIRMEES dont le créneau vient de commencer
     * (startTime ≤ now et la salle n'est pas encore OCCUPEE automatiquement).
     */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.room r
        WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
          AND b.startTime <= :now
          AND b.endTime   >  :now
          AND r.status    <> com.smartcampus.smartcampus.entity.RoomStatus.OCCUPEE
        """)
    java.util.List<Booking> findActiveConfirmedBookings(
            @Param("now") java.time.LocalDateTime now);

    /**
     * SC-123 — Scheduler : réservations CONFIRMEES dont le créneau est terminé
     * (endTime ≤ now) → libérer la salle.
     */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.room r
        WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
          AND b.endTime <= :now
          AND r.status   = com.smartcampus.smartcampus.entity.RoomStatus.OCCUPEE
        """)
    java.util.List<Booking> findFinishedBookings(
            @Param("now") java.time.LocalDateTime now);
}
