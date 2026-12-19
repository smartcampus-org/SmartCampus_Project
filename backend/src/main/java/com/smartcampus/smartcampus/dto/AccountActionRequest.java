package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.Size;

/**
 * Sprint 4 — ADMIN — Motif facultatif d'une action sur un compte (désactivation, réactivation).
 */
public record AccountActionRequest(
        @Size(max = 200, message = "Le motif ne peut pas dépasser 200 caractères")
        String reason
) {}
