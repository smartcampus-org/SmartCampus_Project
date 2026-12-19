package com.smartcampus.smartcampus.entity;

/**
 * Décision D2 — Statut d'une inscription sur liste d'attente.
 * <ul>
 *   <li>ACTIVE  — en attente qu'un créneau se libère</li>
 *   <li>SERVIE  — le créneau s'est libéré, une réservation a été créée</li>
 *   <li>ANNULEE — retirée par l'utilisateur</li>
 *   <li>EXPIREE — le créneau est passé (ou trop proche) sans se libérer</li>
 * </ul>
 */
public enum WaitlistStatus {
    ACTIVE,
    SERVIE,
    ANNULEE,
    EXPIREE
}
