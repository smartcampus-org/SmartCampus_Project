package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.WaitlistStatus;

import java.time.LocalDateTime;

/**
 * D2 — Inscription sur liste d'attente telle que la voit son auteur.
 *
 * @param position rang actuel dans la file (1 = premier servi), null si l'inscription n'est plus active
 */
public record WaitlistResponse(
        Long           id,
        Long           roomId,
        String         roomName,
        String         roomNumber,
        String         buildingName,
        LocalDateTime  startTime,
        LocalDateTime  endTime,
        WaitlistStatus status,
        Integer        position,
        Long           bookingId,
        String         reason,
        LocalDateTime  createdAt
) {}
