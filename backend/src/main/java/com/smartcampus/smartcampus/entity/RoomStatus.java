package com.smartcampus.smartcampus.entity;

/**
 * RM-ROOM-03 / Décision D1 — Statuts d'une salle.
 * <p>
 * Le statut <strong>enregistré</strong> est administratif et ne prend que trois valeurs :
 * <ul>
 *   <li>DISPONIBLE     — salle en service (rôle « ACTIVE » de la décision D1)</li>
 *   <li>EN_MAINTENANCE — travaux, nettoyage : visible mais non réservable (D10)</li>
 *   <li>DESACTIVEE     — soft-delete : salle hors service, masquée pour Étudiant/Professeur</li>
 * </ul>
 * OCCUPEE n'est <strong>jamais enregistré</strong> : il est calculé à l'affichage quand une
 * réservation CONFIRMEE couvre l'instant présent (voir {@code RoomService}).
 * La valeur reste dans l'enum pour l'affichage et pour lire les anciennes données.
 */
public enum RoomStatus {
    DISPONIBLE,
    /** Calculé uniquement (D1) — jamais enregistré ni accepté en entrée. */
    OCCUPEE,
    EN_MAINTENANCE,
    DESACTIVEE
}
