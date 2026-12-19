package com.smartcampus.smartcampus.security.revocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;

/**
 * Sprint 5 — RM-AUTH-07 — Révocations dans Redis : partagées entre instances et conservées
 * au redémarrage de l'application. Chaque clé expire avec le token (TTL natif de Redis).
 * <p>
 * Si Redis ne répond pas, la révocation est quand même gardée en mémoire sur cette instance
 * et la vérification se rabat sur cette copie locale : l'application continue de fonctionner,
 * et l'erreur est écrite dans les logs.
 */
public class RedisRevokedTokenStore implements RevokedTokenStore {

    static final String PREFIX = "smartcampus:revoked-jwt:";
    private static final Logger log = LoggerFactory.getLogger(RedisRevokedTokenStore.class);

    private final StringRedisTemplate redis;
    private final InMemoryRevokedTokenStore fallback = new InMemoryRevokedTokenStore();

    public RedisRevokedTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void revoke(String tokenHash, Instant expiresAt) {
        fallback.revoke(tokenHash, expiresAt);
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) return;
        try {
            redis.opsForValue().set(PREFIX + tokenHash, "1", ttl);
        } catch (RuntimeException e) {
            log.error("Redis indisponible : révocation gardée en mémoire sur cette instance ({})", e.getMessage());
        }
    }

    @Override
    public boolean isRevoked(String tokenHash) {
        if (fallback.isRevoked(tokenHash)) return true;
        try {
            return Boolean.TRUE.equals(redis.hasKey(PREFIX + tokenHash));
        } catch (RuntimeException e) {
            log.error("Redis indisponible : vérification de révocation sur la copie locale ({})", e.getMessage());
            return false;
        }
    }

    @Override
    public String name() {
        return "redis";
    }
}
