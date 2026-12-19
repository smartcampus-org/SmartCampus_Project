package com.smartcampus.smartcampus.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Sprint 5 — RM-STAT — Statistiques de l'Administrateur sur une période.
 */
public record AdminStatsResponse(
        Period period,
        List<RoleCount> usersByRole,
        Occupancy occupancy,
        List<BuildingOccupancy> byBuilding,
        List<RoomUsage> byRoom,
        List<HourSlot> peakHours,
        List<WeekdaySlot> byWeekday,
        RequestOutcomes requestOutcomes,
        List<RoomUsage> mostUsedRooms,
        List<RoomUsage> leastUsedRooms
) {
    /** Période analysée (bornes incluses) et plage d'ouverture utilisée pour le taux d'occupation. */
    public record Period(LocalDate from, LocalDate to, int days, int openingHour, int closingHour) {}

    public record RoleCount(String role, long total, long active) {}

    /** Taux global : heures réservées (confirmées) / heures d'ouverture des salles en service. */
    public record Occupancy(int rooms, double bookedHours, double availableHours, double rate) {}

    public record BuildingOccupancy(Long buildingId, String buildingName, int rooms,
                                    double bookedHours, double availableHours, double rate) {}

    public record RoomUsage(Long roomId, String roomNumber, String roomName, String buildingName,
                            long bookings, double bookedHours, double rate) {}

    /** Heures réservées qui tombent dans la tranche [hour, hour+1[ sur toute la période. */
    public record HourSlot(int hour, double bookedHours) {}

    /** 1 = lundi … 7 = dimanche. */
    public record WeekdaySlot(int day, String label, double bookedHours) {}

    /**
     * Demandes des étudiants créées sur la période, par statut actuel.
     * Les taux portent sur les demandes décidées (confirmées + refusées + expirées).
     */
    public record RequestOutcomes(long total, Map<String, Long> byStatus,
                                  double confirmedRate, double rejectedRate, double expiredRate) {}
}
