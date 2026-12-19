package com.smartcampus.smartcampus.entity;

/**
 * Statuts d'une réservation (décisions D3, D4, D5).
 * <pre>
 * EN_ATTENTE ──► CONFIRMEE   (validation par le Personnel)
 *            ──► REFUSEE     (refus par le Personnel)
 *            ──► EXPIREE     (aucune réponse à temps — D5)
 * EN_ATTENTE / CONFIRMEE ──► ANNULEE (annulation avant le début — D4)
 * </pre>
 * Les réservations des Professeurs et du Personnel sont créées directement CONFIRMEE (D3).
 * Seules EN_ATTENTE et CONFIRMEE bloquent un créneau.
 */
public enum BookingStatus {
    EN_ATTENTE,
    CONFIRMEE,
    REFUSEE,
    EXPIREE,
    ANNULEE;

    /** Vrai si la réservation occupe (ou réserve) son créneau. */
    public boolean blocksSlot() {
        return this == EN_ATTENTE || this == CONFIRMEE;
    }
}
