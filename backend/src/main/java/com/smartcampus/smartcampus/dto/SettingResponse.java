package com.smartcampus.smartcampus.dto;

import java.time.LocalDateTime;

/**
 * Sprint 5 — RM-PARAM — Paramètre affiché dans l'écran de l'Administrateur.
 *
 * @param modified vrai si la valeur diffère de la valeur par défaut (enregistrée en base)
 */
public record SettingResponse(
        String key,
        String group,
        String label,
        String description,
        String type,
        String value,
        String defaultValue,
        Integer min,
        Integer max,
        boolean modified,
        LocalDateTime updatedAt,
        String updatedBy
) {}
