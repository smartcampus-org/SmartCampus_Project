package com.smartcampus.smartcampus.entity;

/**
 * RM-ROOM-03 — Statuts possibles d'une salle.
 * <ul>
 *   <li>DISPONIBLE     — salle libre, réservable</li>
 *   <li>OCCUPEE        — calculé automatiquement (réservation active)</li>
 *   <li>EN_MAINTENANCE — travaux, nettoyage, etc.</li>
 *   <li>DESACTIVEE     — soft-delete : salle hors service (RM-ROOM-09)</li>
 * </ul>
 */
public enum RoomStatus {
    DISPONIBLE,
    OCCUPEE,
    EN_MAINTENANCE,
    DESACTIVEE
}
