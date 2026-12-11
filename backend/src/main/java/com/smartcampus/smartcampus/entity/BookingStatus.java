package com.smartcampus.smartcampus.entity;

/**
 * SC-124 — Statuts possibles d'une réservation de salle.
 * <ul>
 *   <li>EN_ATTENTE  — demande soumise, en attente de validation</li>
 *   <li>CONFIRMEE   — réservation acceptée et confirmée</li>
 *   <li>ANNULEE     — réservation annulée (par l'utilisateur ou un admin)</li>
 * </ul>
 */
public enum BookingStatus {
    EN_ATTENTE,
    CONFIRMEE,
    ANNULEE
}
