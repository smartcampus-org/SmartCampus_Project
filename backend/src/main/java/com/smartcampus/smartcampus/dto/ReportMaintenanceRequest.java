package com.smartcampus.smartcampus.dto;

/**
 * Sprint 4 — SIGNAL — Mettre la salle en maintenance depuis un signalement (RM-REP-06).
 * {@code confirmCancellation=true} annule les réservations futures de la salle (D1, RM-ROOM-07).
 */
public record ReportMaintenanceRequest(Boolean confirmCancellation) {

    public boolean cancellationConfirmed() {
        return Boolean.TRUE.equals(confirmCancellation);
    }
}
