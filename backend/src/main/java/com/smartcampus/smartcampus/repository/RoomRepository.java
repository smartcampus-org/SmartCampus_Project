package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.Room;
import com.smartcampus.smartcampus.entity.RoomStatus;
import com.smartcampus.smartcampus.entity.RoomType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * BACKEND 2 — Requêtes de consultation et de recherche des salles.
 */
public interface RoomRepository extends JpaRepository<Room, Long>,
        JpaSpecificationExecutor<Room> {

    /** Vérifie l'unicité du numéro dans un bâtiment. */
    boolean existsByRoomNumberAndBuildingId(String roomNumber, Long buildingId);

    /** Recherche par numéro exact dans un bâtiment. */
    Optional<Room> findByRoomNumberAndBuildingId(String roomNumber, Long buildingId);

    /** Toutes les salles d'un bâtiment. */
    List<Room> findByBuildingId(Long buildingId);

    /** Salles filtrées par statut, avec pagination. */
    Page<Room> findByStatus(RoomStatus status, Pageable pageable);

    /** Salles filtrées par type, avec pagination. */
    Page<Room> findByType(RoomType type, Pageable pageable);

    /** Salles disponibles avec capacité minimale. */
    @Query("SELECT r FROM Room r WHERE r.status = 'DISPONIBLE' AND r.capacity >= :minCapacity")
    List<Room> findAvailableWithMinCapacity(@Param("minCapacity") int minCapacity);

    /**
     * BACKEND 2 / D1 / D10 — Recherche multi-critères avec filtres optionnels.
     * <ul>
     *   <li>{@code status} : statut <strong>enregistré</strong> (DISPONIBLE, EN_MAINTENANCE, DESACTIVEE)</li>
     *   <li>{@code occupied} : D1 — TRUE = occupée maintenant, FALSE = libre maintenant, null = sans filtre</li>
     *   <li>{@code hideDisabled} : D10 — TRUE pour Étudiant/Professeur (DESACTIVEE masquée)</li>
     * </ul>
     */
    @Query("""
            SELECT DISTINCT r FROM Room r
            JOIN r.building b
            WHERE (:keyword IS NULL
                   OR LOWER(r.roomNumber) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(r.name)       LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.name)       LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status     IS NULL OR r.status   = :status)
              AND (:type       IS NULL OR r.type     = :type)
              AND (:buildingId IS NULL OR b.id       = :buildingId)
              AND (:minCapacity IS NULL OR r.capacity >= :minCapacity)
              AND (:hideDisabled = FALSE
                   OR r.status <> com.smartcampus.smartcampus.entity.RoomStatus.DESACTIVEE)
              AND (:occupied IS NULL
                   OR (:occupied = TRUE AND EXISTS (
                         SELECT 1 FROM Booking bk
                         WHERE bk.room = r
                           AND bk.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
                           AND bk.startTime <= :now AND bk.endTime > :now))
                   OR (:occupied = FALSE AND NOT EXISTS (
                         SELECT 1 FROM Booking bk
                         WHERE bk.room = r
                           AND bk.status = com.smartcampus.smartcampus.entity.BookingStatus.CONFIRMEE
                           AND bk.startTime <= :now AND bk.endTime > :now)))
            """)
    Page<Room> search(
            @Param("keyword")      String keyword,
            @Param("status")       RoomStatus status,
            @Param("type")         RoomType type,
            @Param("buildingId")   Long buildingId,
            @Param("minCapacity")  Integer minCapacity,
            @Param("hideDisabled") boolean hideDisabled,
            @Param("occupied")     Boolean occupied,
            @Param("now")          java.time.LocalDateTime now,
            Pageable pageable
    );

    /** D1 — Salles dont le statut enregistré est OCCUPEE (anciennes données à migrer). */
    List<Room> findByStatus(RoomStatus status);

    /** Toutes les salles avec JOIN sur building pour éviter LazyInitializationException. */
    @Query("""
            SELECT DISTINCT r FROM Room r
            JOIN FETCH r.building b
            WHERE 1=1
            """)
    List<Room> findAllWithBuilding();

    /** Pagination complète avec JOIN building (évite N+1 / LazyInit). */
    @Query(value = """
            SELECT DISTINCT r FROM Room r
            JOIN FETCH r.building b
            """,
           countQuery = "SELECT COUNT(r) FROM Room r")
    Page<Room> findAllWithBuildingPaged(Pageable pageable);
    @Query("SELECT DISTINCT r FROM Room r LEFT JOIN FETCH r.equipments LEFT JOIN FETCH r.building WHERE r.status = 'DISPONIBLE'")
    List<Room> findAvailable();

    /** BACKEND 6 — Toutes les salles avec leurs équipements (pour export CSV). */
    @Query("SELECT DISTINCT r FROM Room r LEFT JOIN FETCH r.equipments LEFT JOIN FETCH r.building")
    List<Room> findAllWithEquipmentsAndBuilding();
}
