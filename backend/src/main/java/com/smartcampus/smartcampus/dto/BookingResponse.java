package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.BookingStatus;

import java.time.LocalDateTime;

/**
 * SC-124 — Réservation telle qu'affichée à son auteur et au Personnel.
 *
 * @param expiresAt      D5 — instant où une demande EN_ATTENTE expirera (null sinon)
 * @param decisionReason D3 — motif du refus ou de l'annulation par le Personnel
 * @param userName       auteur de la réservation (utile au Personnel qui valide)
 */
public record BookingResponse(
        Long            id,
        Long            roomId,
        String          roomName,
        String          roomNumber,
        String          buildingName,
        int             roomCapacity,
        LocalDateTime   startTime,
        LocalDateTime   endTime,
        BookingStatus   status,
        String          reason,
        LocalDateTime   createdAt,
        LocalDateTime   expiresAt,
        String          decisionReason,
        String          userName,
        String          userEmail,
        String          userRole
) {}
