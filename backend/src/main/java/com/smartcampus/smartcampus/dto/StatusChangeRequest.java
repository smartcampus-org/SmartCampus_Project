package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.RoomStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * BACKEND 5 / D1 — Payload pour changer le statut d'une salle.
 *
 * @param confirmCancellation D1 — à {@code true}, le Personnel confirme l'annulation des
 *                            réservations futures de la salle (mise en maintenance ou désactivation)
 */
public record StatusChangeRequest(

        @NotNull(message = "Le nouveau statut est obligatoire")
        RoomStatus newStatus,

        @Size(max = 300, message = "La raison ne peut pas dépasser 300 caractères")
        String reason,

        Boolean confirmCancellation

) {
    public StatusChangeRequest(RoomStatus newStatus, String reason) {
        this(newStatus, reason, Boolean.FALSE);
    }

    public boolean cancellationConfirmed() {
        return Boolean.TRUE.equals(confirmCancellation);
    }
}
