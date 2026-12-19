package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * D2 — Inscription sur la liste d'attente d'un créneau déjà réservé.
 */
public record WaitlistRequest(

        @NotNull(message = "L'identifiant de la salle est obligatoire")
        Long roomId,

        @NotNull(message = "La date de début est obligatoire")
        @Future(message = "La date de début doit être dans le futur")
        LocalDateTime startTime,

        @NotNull(message = "La date de fin est obligatoire")
        @Future(message = "La date de fin doit être dans le futur")
        LocalDateTime endTime,

        @Size(max = 500, message = "Le motif ne peut pas dépasser 500 caractères")
        String reason
) {}
