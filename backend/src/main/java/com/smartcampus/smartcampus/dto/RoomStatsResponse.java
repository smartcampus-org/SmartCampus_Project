package com.smartcampus.smartcampus.dto;

import java.util.List;

/**
 * SC-50 — Statistiques d'occupation des salles.
 */
public record RoomStatsResponse(
        long total,
        long disponible,
        long occupee,
        long enMaintenance,
        long desactivee,
        double tauxDisponibilite,     // % salles DISPONIBLE sur total actif
        List<BuildingStats> parBatiment
) {
    public record BuildingStats(
            Long   buildingId,
            String buildingName,
            long   total,
            long   disponible,
            long   occupee,
            long   enMaintenance,
            long   desactivee
    ) {}
}
