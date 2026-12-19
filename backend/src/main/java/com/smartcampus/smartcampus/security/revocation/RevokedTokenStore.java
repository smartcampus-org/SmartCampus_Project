package com.smartcampus.smartcampus.security.revocation;

import java.time.Instant;

/**
 * RM-AUTH-07 — Stockage des JWT révoqués (déconnexion).
 * <p>
 * Seule l'empreinte SHA-256 du token est stockée, jusqu'à son expiration naturelle.
 * Deux implémentations, choisies par {@code app.token-blacklist.store} :
 * {@code memory} (défaut, une seule instance) ou {@code redis} (Sprint 5, partagé et persistant).
 */
public interface RevokedTokenStore {

    void revoke(String tokenHash, Instant expiresAt);

    boolean isRevoked(String tokenHash);

    /** Nom affiché dans les logs et la documentation. */
    String name();
}
