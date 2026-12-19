package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Sprint 4 — ADMIN — Changement de rôle (RM-AUTH-12 à 14).
 */
public record RoleChangeRequest(

        @NotBlank(message = "Le rôle est obligatoire")
        @Pattern(regexp = "ETUDIANT|PROFESSEUR|PERSONNEL|ADMIN",
                 message = "Rôle inconnu : ETUDIANT, PROFESSEUR, PERSONNEL ou ADMIN")
        String role,

        @Size(max = 200, message = "Le motif ne peut pas dépasser 200 caractères")
        String reason
) {}
