package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.ReportCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Sprint 4 — SIGNAL — Signaler un problème dans une salle (RM-REP-02).
 */
public record ReportRequest(

        @NotNull(message = "La salle est obligatoire")
        Long roomId,

        @NotNull(message = "La catégorie est obligatoire")
        ReportCategory category,

        @NotBlank(message = "La description est obligatoire")
        @Size(min = 10, max = 1000, message = "La description doit contenir entre 10 et 1000 caractères")
        String description,

        /** RM-REP-07 — Facultatif : équipement de la salle concerné par le problème. */
        Long equipmentId
) {
    /** Constructeur sans équipement (signalement sur la salle entière). */
    public ReportRequest(Long roomId, ReportCategory category, String description) {
        this(roomId, category, description, null);
    }
}
