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
     * Priorité enseignant — réservations EN_ATTENTE ou CONFIRMEE qui chevauchent le créneau,
     * avec leur propriétaire et son rôle (pour savoir si elles peuvent céder la place).
     */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.user u
        LEFT JOIN FETCH u.role
        JOIN FETCH b.room
        WHERE b.room.id = :roomId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND (:excludeId IS NULL OR b.id <> :excludeId)
          AND b.startTime < :endTime
          AND b.endTime   > :startTime
        """)
    java.util.List<Booking> findBlocking(
            @Param("roomId")    Long roomId,
            @Param("startTime") java.time.LocalDateTime startTime,
            @Param("endTime")   java.time.LocalDateTime endTime,
            @Param("excludeId") Long excludeId);

    // =========================================================================
    // D1 — Occupation calculée (plus de statut OCCUPEE enregistré)
    // =========================================================================

    /** D1 — Identifiants des salles occupées à l'instant {@code now} (réservation CONFIRMEE en cours). */
    @Query("""
        SELECT DISTINCT b.room.id FROM Booking b
        WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
          AND b.startTime <= :now
          AND b.endTime   >  :now
        """)
    java.util.List<Long> findOccupiedRoomIds(@Param("now") java.time.LocalDateTime now);

    /** D1 — Vrai si une réservation CONFIRMEE est en cours dans la salle. */
    @Query("""
        SELECT COUNT(b) > 0 FROM Booking b
        WHERE b.room.id = :roomId
          AND b.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
          AND b.startTime <= :now
          AND b.endTime   >  :now
        """)
    boolean existsOngoingConfirmed(@Param("roomId") Long roomId,
                                   @Param("now") java.time.LocalDateTime now);

    /** D1 / RG-PERS-05 — Réservations actives (EN_ATTENTE, CONFIRMEE) d'une salle qui n'ont pas commencé. */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.user u
        WHERE b.room.id = :roomId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND b.startTime > :now
        ORDER BY b.startTime
        """)
    java.util.List<Booking> findFutureActiveByRoom(@Param("roomId") Long roomId,
                                                   @Param("now") java.time.LocalDateTime now);

    // =========================================================================
    // D3 / D5 — Validation par le Personnel et expiration
    // =========================================================================

    /** D3 — Demandes EN_ATTENTE à traiter par le Personnel, la plus proche en premier. */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.user u
            JOIN FETCH u.role
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE
            ORDER BY b.startTime ASC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE
            """
    )
    Page<Booking> findPending(Pageable pageable);

    /** D5 — Toutes les demandes EN_ATTENTE (le planificateur calcule leur échéance). */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.user
        JOIN FETCH b.room r
        WHERE b.status = com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE
        """)
    java.util.List<Booking> findAllPending();

    /** D2 — Vrai si l'utilisateur a déjà une réservation active qui chevauche ce créneau dans la salle. */
    @Query("""
        SELECT COUNT(b) > 0 FROM Booking b
        WHERE b.room.id = :roomId
          AND b.user.id = :userId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND b.startTime < :endTime
          AND b.endTime   > :startTime
        """)
    boolean existsUserBookingOnSlot(@Param("roomId") Long roomId,
                                    @Param("userId") Long userId,
                                    @Param("startTime") java.time.LocalDateTime startTime,
                                    @Param("endTime") java.time.LocalDateTime endTime);

    // =========================================================================
    // SC-128 — Historique des réservations passées avec filtres date + salle
    // =========================================================================

    /**
     * SC-128 — Retourne les réservations passées (endTime &lt; now) de l'utilisateur,
     * avec filtres optionnels sur la date de début et le nom/numéro de la salle.
     * <p>
     * Triées par startTime DESC (les plus récentes en premier).
     * Les réservations ANNULEE sont incluses (elles font partie de l'historique).
     *
     * @param email     email de l'utilisateur connecté
     * @param now       instant courant (endTime doit être avant)
     * @param fromDate  filtre optionnel : réservations dont startTime >= fromDate
     * @param toDate    filtre optionnel : réservations dont startTime <= toDate
     * @param roomName  filtre optionnel : recherche partielle sur nom ou numéro de salle
     */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.user.email = :email
              AND b.endTime < :now
              AND (:fromDate IS NULL OR b.startTime >= :fromDate)
              AND (:toDate   IS NULL OR b.startTime <= :toDate)
              AND (:roomName IS NULL
                   OR LOWER(r.name)       LIKE LOWER(CONCAT('%', :roomName, '%'))
                   OR LOWER(r.roomNumber) LIKE LOWER(CONCAT('%', :roomName, '%')))
            ORDER BY b.startTime DESC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            JOIN b.room r
            WHERE b.user.email = :email
              AND b.endTime < :now
              AND (:fromDate IS NULL OR b.startTime >= :fromDate)
              AND (:toDate   IS NULL OR b.startTime <= :toDate)
              AND (:roomName IS NULL
                   OR LOWER(r.name)       LIKE LOWER(CONCAT('%', :roomName, '%'))
                   OR LOWER(r.roomNumber) LIKE LOWER(CONCAT('%', :roomName, '%')))
            """
    )
    Page<Booking> findHistoryByUser(
            @Param("email")    String email,
            @Param("now")      java.time.LocalDateTime now,
            @Param("fromDate") java.time.LocalDateTime fromDate,
            @Param("toDate")   java.time.LocalDateTime toDate,
            @Param("roomName") String roomName,
            Pageable pageable);

    /** Sprint 4 — ADMIN — Réservations actives (EN_ATTENTE, CONFIRMEE) d'un utilisateur qui n'ont pas commencé. */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.room r
        WHERE b.user.id = :userId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND b.startTime > :now
        ORDER BY b.startTime
        """)
    java.util.List<Booking> findFutureActiveByUser(@Param("userId") Long userId,
                                                   @Param("now") java.time.LocalDateTime now);

    /** Sprint 4 — ADMIN — Nombre total de réservations d'un utilisateur (fiche utilisateur). */
    long countByUserId(Long userId);

    // =========================================================================
    // Sprint 5 — Quotas, tableaux de bord et statistiques
    // =========================================================================

    /** RM-PARAM — Réservations EN_ATTENTE ou CONFIRMEE d'un utilisateur qui ne sont pas terminées. */
    @Query("""
        SELECT COUNT(b) FROM Booking b
        WHERE b.user.id = :userId
          AND b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND b.endTime > :now
        """)
    long countFutureActiveByUser(@Param("userId") Long userId, @Param("now") java.time.LocalDateTime now);

    /** RM-PARAM — Réservations d'un statut donné d'un utilisateur qui ne sont pas terminées. */
    @Query("""
        SELECT COUNT(b) FROM Booking b
        WHERE b.user.id = :userId AND b.status = :status AND b.endTime > :now
        """)
    long countFutureByUserAndStatus(@Param("userId") Long userId,
                                    @Param("status") com.smartcampus.smartcampus.entity.BookingStatus status,
                                    @Param("now") java.time.LocalDateTime now);

    /** Tableaux de bord — Réservations qui chevauchent une période, avec salle et bâtiment. */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.room r
        LEFT JOIN FETCH r.building
        JOIN FETCH b.user u
        WHERE b.status IN :statuses
          AND b.startTime < :to
          AND b.endTime   > :from
        ORDER BY b.startTime
        """)
    java.util.List<Booking> findOverlapping(@Param("statuses") java.util.Collection<com.smartcampus.smartcampus.entity.BookingStatus> statuses,
                                            @Param("from") java.time.LocalDateTime from,
                                            @Param("to") java.time.LocalDateTime to);

    /** RM-STAT-04 — Réservations créées sur une période, comptées par statut. */
    @Query("""
        SELECT b.status, COUNT(b) FROM Booking b
        WHERE b.createdAt >= :from AND b.createdAt < :to
          AND (:studentOnly = false OR b.user.role.name = 'ETUDIANT')
        GROUP BY b.status
        """)
    java.util.List<Object[]> countByStatusCreatedBetween(@Param("from") java.time.LocalDateTime from,
                                                         @Param("to") java.time.LocalDateTime to,
                                                         @Param("studentOnly") boolean studentOnly);

    /** Tableau de bord Admin — Réservations EN_ATTENTE ou CONFIRMEE qui commencent sur la période. */
    @Query("""
        SELECT COUNT(b) FROM Booking b
        WHERE b.status IN (
              com.smartcampus.smartcampus.entity.BookingStatus.EN_ATTENTE,
              com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE)
          AND b.startTime >= :from AND b.startTime < :to
        """)
    long countActiveStartingBetween(@Param("from") java.time.LocalDateTime from,
                                    @Param("to") java.time.LocalDateTime to);

    long countByStatus(com.smartcampus.smartcampus.entity.BookingStatus status);
}
