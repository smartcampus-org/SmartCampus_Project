package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Sprint 5 — RM-PERS-02 — Valider ou refuser plusieurs demandes d'un coup (Personnel).
 *
 * @param ids    demandes à traiter (1 à 50)
 * @param action APPROVE ou REJECT
 * @param reason motif commun, obligatoire pour un refus (300 caractères), transmis à chaque étudiant
 */
public record BulkDecisionRequest(
        @NotEmpty(message = "Sélectionnez au moins une demande")
        @Size(max = 50, message = "50 demandes au maximum à la fois")
        List<@NotNull Long> ids,

        @NotNull(message = "L'action est obligatoire")
        @Pattern(regexp = "APPROVE|REJECT", message = "Action attendue : APPROVE ou REJECT")
        String action,

        @Size(max = 300, message = "Le motif ne peut pas dépasser 300 caractères")
        String reason
) {}
