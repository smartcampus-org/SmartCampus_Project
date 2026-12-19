package com.smartcampus.smartcampus.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sprint 5 — RM-PERS-01 — Vue du jour du Personnel.
 */
public record StaffDashboardResponse(
        LocalDate date,
        LocalDateTime generatedAt,
        long pendingCount,
        List<BookingResponse> pendingSoonest,
        List<BookingResponse> todaySchedule,
        List<OccupiedRoom> occupiedNow,
        List<MaintenanceRoom> inMaintenance,
        long openReports,
        long inProgressReports,
        List<ReportResponse> oldestReports,
        long equipmentOutOfOrder
) {
    /** Salle occupée maintenant par une réservation confirmée. */
    public record OccupiedRoom(Long roomId, String roomNumber, String roomName, String buildingName,
                               Long bookingId, String bookedBy, LocalDateTime until) {}

    /** Salle en maintenance, depuis sa dernière mise à jour. */
    public record MaintenanceRoom(Long roomId, String roomNumber, String roomName, String buildingName,
                                  LocalDateTime since, long openReports) {}
}
