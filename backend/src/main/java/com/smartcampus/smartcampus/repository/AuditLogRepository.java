package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * SC-94 / RM-SEC-05 — Accès au journal d'audit.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    List<AuditLog> findByEmailOrderByCreatedAtDesc(String email);

    List<AuditLog> findByEventTypeOrderByCreatedAtDesc(String eventType);

    /** Entrées paginées par email (pour la vue Admin). */
    Page<AuditLog> findByEmail(String email, Pageable pageable);

    /** Toutes les entrées paginées, les plus récentes en premier. */
    Page<AuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** Entrées filtrées par type d'événement et période. */
    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:eventType IS NULL OR a.eventType = :eventType)
              AND (:from IS NULL OR a.createdAt >= :from)
              AND (:to   IS NULL OR a.createdAt <= :to)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditLog> findFiltered(
            @Param("eventType") String eventType,
            @Param("from")      LocalDateTime from,
            @Param("to")        LocalDateTime to,
            Pageable pageable
    );

    /** Nombre d'échecs récents pour un email (pour le verrouillage). */
    @Query("""
            SELECT COUNT(a) FROM AuditLog a
            WHERE a.email = :email
              AND a.eventType = 'LOGIN_FAILURE'
              AND a.createdAt >= :since
            """)
    long countRecentFailures(@Param("email") String email,
                             @Param("since") LocalDateTime since);

    /** Sprint 4 — Journal de sécurité : types d'événements présents (liste du filtre). */
    @Query("SELECT DISTINCT a.eventType FROM AuditLog a ORDER BY a.eventType")
    List<String> findDistinctEventTypes();

    /** Sprint 5 — Tableau de bord Admin : événements d'un type depuis une date. */
    long countByEventTypeAndCreatedAtAfter(String eventType, LocalDateTime since);

    /** Sprint 4 — Fiche utilisateur : dernières actions. */
    List<AuditLog> findTop10ByEmailOrderByCreatedAtDesc(String email);
}
