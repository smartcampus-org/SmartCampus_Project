package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Sprint 4 — SIGNAL — Problème signalé dans une salle par un Étudiant ou un Professeur,
 * traité par le Personnel.
 */
@Entity
@Table(
    name = "problem_reports",
    indexes = {
        @Index(name = "idx_report_room",     columnList = "room_id"),
        @Index(name = "idx_report_reporter", columnList = "reporter_id"),
        @Index(name = "idx_report_status",   columnList = "status"),
        @Index(name = "idx_report_equipment", columnList = "equipment_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class ProblemReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    /**
     * RM-REP-07 — Équipement précis de la salle visé par le signalement (facultatif).
     * Mis à null si l'équipement est supprimé de l'inventaire ; {@link #equipmentName} garde son nom.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id")
    private Equipment equipment;

    /** Nom de l'équipement au moment du signalement (historique). */
    @Column(name = "equipment_name", length = 150)
    private String equipmentName;

    /**
     * RM-REP-08 — Vrai si c'est ce signalement qui a mis l'équipement hors service :
     * sa résolution le remettra en service (RM-REP-09).
     */
    @Column(name = "equipment_marked_broken", nullable = false)
    private boolean equipmentMarkedBroken = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReportCategory category;

    @Column(nullable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status = ReportStatus.OUVERT;

    /** Dernier commentaire du Personnel (visible par l'auteur). */
    @Column(name = "staff_comment", length = 500)
    private String staffComment;

    /** Email du membre du Personnel qui a traité le signalement en dernier. */
    @Column(name = "handled_by", length = 150)
    private String handledBy;

    /** Vrai si la salle a été mise en maintenance depuis ce signalement (RM-REP-06). */
    @Column(name = "maintenance_requested", nullable = false)
    private boolean maintenanceRequested = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
