package com.smartcampus.smartcampus.dto;

import java.util.List;

/**
 * Sprint 5 — RM-PERS-02 — Résultat d'un traitement groupé : chaque demande est traitée
 * séparément, une erreur sur l'une n'annule pas les autres.
 */
public record BulkDecisionResponse(
        String action,
        int requested,
        int succeeded,
        int failed,
        List<Item> results
) {
    /** Résultat pour une demande : statut obtenu, ou message d'erreur. */
    public record Item(Long id, boolean success, String status, String roomNumber, String message) {}
}
