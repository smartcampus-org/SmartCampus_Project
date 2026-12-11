package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * SC-123 — Corps de la requête de création d'une réservation.
 */
public record BookingRequest(

        @NotNull(message = "L'identifiant de la salle est obligatoire")
        Long roomId,

        @NotNull(message = "La date de début est obligatoire")
        @Future(message = "La date de début doit être dans le futur")
        LocalDateTime startTime,

        @NotNull(message = "La date de fin est obligatoire")
        @Future(message = "La date de fin doit être dans le futur")
        LocalDateTime endTime,

        /** Motif ou objet de la réservation (facultatif). */
        String reason
) {}
