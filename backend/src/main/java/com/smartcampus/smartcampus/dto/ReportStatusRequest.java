package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Sprint 4 — SIGNAL — Le Personnel fait avancer un signalement (RM-REP-04).
 */
public record ReportStatusRequest(

        @NotNull(message = "Le nouveau statut est obligatoire")
        ReportStatus status,

        @Size(max = 500, message = "Le commentaire ne peut pas dépasser 500 caractères")
        String comment
) {}
