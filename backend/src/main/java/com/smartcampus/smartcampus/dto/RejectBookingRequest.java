package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.Size;

/**
 * D3 — Refus d'une demande de réservation par le Personnel.
 *
 * @param reason motif du refus, transmis à l'étudiant (obligatoire, vérifié par BookingService)
 */
public record RejectBookingRequest(
        @Size(max = 300, message = "Le motif ne peut pas dépasser 300 caractères")
        String reason
) {}
