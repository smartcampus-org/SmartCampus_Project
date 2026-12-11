package com.smartcampus.smartcampus.dto;

import java.time.LocalDateTime;

/**
 * SC-127 — Réponse à la vérification de disponibilité d'un créneau.
 *
 * @param available  true si le créneau est libre, false s'il est en conflit
 * @param roomId     identifiant de la salle vérifiée
 * @param startTime  début du créneau vérifié
 * @param endTime    fin du créneau vérifié
 * @param message    message lisible décrivant le résultat
 */
public record SlotAvailabilityResponse(
        boolean       available,
        Long          roomId,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String        message
) {}
