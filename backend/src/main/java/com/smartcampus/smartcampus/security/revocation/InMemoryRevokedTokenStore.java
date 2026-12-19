package com.smartcampus.smartcampus.security.revocation;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RM-AUTH-07 — Révocations en mémoire (développement, une seule instance).
 * Limites : perdues au redémarrage, non partagées entre instances. Purge à chaque ajout.
 */
public class InMemoryRevokedTokenStore implements RevokedTokenStore {

    private final Map<String, Instant> revoked = new ConcurrentHashMap<>();

    @Override
    public void revoke(String tokenHash, Instant expiresAt) {
        revoked.put(tokenHash, expiresAt);
        Instant now = Instant.now();
        revoked.entrySet().removeIf(e -> now.isAfter(e.getValue()));
    }

    @Override
    public boolean isRevoked(String tokenHash) {
        Instant exp = revoked.get(tokenHash);
        if (exp == null) return false;
        if (Instant.now().isAfter(exp)) {
            revoked.remove(tokenHash);
            return false;
        }
        return true;
    }

    @Override
    public String name() {
        return "memory";
    }

    public int size() {
        return revoked.size();
    }
}
