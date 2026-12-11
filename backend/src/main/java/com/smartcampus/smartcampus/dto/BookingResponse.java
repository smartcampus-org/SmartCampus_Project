package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.BookingStatus;

import java.time.LocalDateTime;

/**
 * SC-124 — Réponse résumée d'une réservation pour l'utilisateur connecté.
 * Contient les informations visibles dans la liste "Mes réservations".
 */
public record BookingResponse(
        Long            id,
        String          roomName,
        String          roomNumber,
        String          buildingName,
        LocalDateTime   startTime,
        LocalDateTime   endTime,
        BookingStatus   status,
        String          reason,
        LocalDateTime   createdAt
) {}
