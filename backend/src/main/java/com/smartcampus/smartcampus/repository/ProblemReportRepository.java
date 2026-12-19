package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.ProblemReport;
import com.smartcampus.smartcampus.entity.ReportCategory;
import com.smartcampus.smartcampus.entity.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * Sprint 4 — SIGNAL — Accès aux signalements.
 */
public interface ProblemReportRepository extends JpaRepository<ProblemReport, Long> {

    /** Signalements de l'auteur, du plus récent au plus ancien. */
    @Query(value = """
        SELECT p FROM ProblemReport p
        JOIN FETCH p.room r
        LEFT JOIN FETCH r.building
        WHERE p.reporter.email = :email
        ORDER BY p.createdAt DESC, p.id DESC
        """,
        countQuery = "SELECT COUNT(p) FROM ProblemReport p WHERE p.reporter.email = :email")
    Page<ProblemReport> findByReporterEmail(@Param("email") String email, Pageable pageable);

    /** Vue du Personnel : filtre facultatif par statut et par salle ; les plus anciens ouverts d'abord. */
    @Query(value = """
        SELECT p FROM ProblemReport p
        JOIN FETCH p.room r
        LEFT JOIN FETCH r.building
        JOIN FETCH p.reporter u
        WHERE p.status IN :statuses
          AND (:roomId IS NULL OR r.id = :roomId)
        ORDER BY p.createdAt ASC, p.id ASC
        """,
        countQuery = """
        SELECT COUNT(p) FROM ProblemReport p
        WHERE p.status IN :statuses
          AND (:roomId IS NULL OR p.room.id = :roomId)
        """)
    Page<ProblemReport> findForStaff(@Param("statuses") Collection<ReportStatus> statuses,
                                     @Param("roomId") Long roomId,
                                     Pageable pageable);

    /** RM-REP-03 — Doublon : même auteur, même salle, même catégorie, encore ouvert ou en cours. */
    boolean existsByReporterIdAndRoomIdAndCategoryAndStatusIn(Long reporterId, Long roomId,
                                                             ReportCategory category,
                                                             Collection<ReportStatus> statuses);

    /** RM-REP-03 — Variante sans équipement : seuls les signalements « salle entière » comptent. */
    boolean existsByReporterIdAndRoomIdAndCategoryAndEquipmentIsNullAndStatusIn(Long reporterId, Long roomId,
                                                                               ReportCategory category,
                                                                               Collection<ReportStatus> statuses);

    /** RM-REP-03 — Doublon sur un équipement : même auteur, même équipement, encore ouvert ou en cours. */
    boolean existsByReporterIdAndEquipmentIdAndStatusIn(Long reporterId, Long equipmentId,
                                                        Collection<ReportStatus> statuses);

    /** RM-REP-09 — Autres signalements non résolus sur le même équipement, du plus ancien au plus récent. */
    List<ProblemReport> findByEquipmentIdAndStatusInAndIdNotOrderByCreatedAtAsc(Long equipmentId,
                                                                               Collection<ReportStatus> statuses,
                                                                               Long excludedId);

    /** Suppression d'un équipement : les signalements gardent son nom mais perdent le lien. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ProblemReport p SET p.equipment = null, p.equipmentMarkedBroken = false WHERE p.equipment.id = :equipmentId")
    int detachEquipment(@Param("equipmentId") Long equipmentId);

    long countByStatus(ReportStatus status);

    /** Sprint 5 — Tableau de bord du Personnel : signalements non résolus d'une salle. */
    long countByRoomIdAndStatusIn(Long roomId, Collection<ReportStatus> statuses);
}
