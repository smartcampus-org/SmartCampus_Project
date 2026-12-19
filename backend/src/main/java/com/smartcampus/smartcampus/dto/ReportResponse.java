package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.ReportCategory;
import com.smartcampus.smartcampus.entity.ReportStatus;
import com.smartcampus.smartcampus.entity.RoomStatus;

import java.time.LocalDateTime;

/**
 * Sprint 4 — SIGNAL — Signalement renvoyé au frontend.
 */
public record ReportResponse(
        Long           id,
        Long           roomId,
        String         roomNumber,
        String         roomName,
        String         buildingName,
        RoomStatus     roomStatus,
        Long           equipmentId,
        String         equipmentName,
        Boolean        equipmentFunctional,
        boolean        equipmentMarkedBroken,
        ReportCategory category,
        String         description,
        ReportStatus   status,
        String         staffComment,
        boolean        maintenanceRequested,
        String         reporterName,
        String         reporterEmail,
        String         reporterRole,
        LocalDateTime  createdAt,
        LocalDateTime  updatedAt,
        LocalDateTime  resolvedAt
) {}
