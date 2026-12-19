package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Sprint 5 — RM-PARAM-02 — Valeurs à modifier (clé → nouvelle valeur).
 * Une valeur vide remet le paramètre à sa valeur par défaut.
 */
public record SettingsUpdateRequest(
        @NotEmpty(message = "Aucun paramètre à modifier")
        Map<String, String> values,

        @Size(max = 200, message = "Le motif ne peut pas dépasser 200 caractères")
        String reason
) {}
