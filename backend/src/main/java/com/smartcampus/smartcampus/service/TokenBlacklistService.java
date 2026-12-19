package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.security.revocation.InMemoryRevokedTokenStore;
import com.smartcampus.smartcampus.security.revocation.RevokedTokenStore;

import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;
import java.util.HexFormat;

/**
 * RM-AUTH-07 — Blacklist JWT côté serveur (déconnexion).
 * <p>
 * Sprint 5 : le stockage est délégué à un {@link RevokedTokenStore} :
 * <ul>
 *   <li>{@code memory} (défaut) : en mémoire, perdu au redémarrage, non partagé entre instances ;</li>
 *   <li>{@code redis} : partagé entre instances et conservé au redémarrage, chaque entrée expire
 *       avec le token (TTL Redis).</li>
 * </ul>
 * On ne stocke jamais le token lui-même, seulement son empreinte SHA-256.
 *
 * @see JwtService#revokeToken(String)
 * @see JwtService#isTokenValid(String)
 */
@Service
public class TokenBlacklistService {

    private final RevokedTokenStore store;

    /** Stockage en mémoire (tests unitaires). */
    public TokenBlacklistService() {
        this(new InMemoryRevokedTokenStore());
    }

    @Autowired
    public TokenBlacklistService(RevokedTokenStore store) {
        this.store = store;
    }

    /** Ajoute un token à la blacklist jusqu'à son expiration naturelle. */
    public void blacklist(String token, Claims claims) {
        Date exp = claims.getExpiration();
        if (exp != null) {
            store.revoke(hash(token), exp.toInstant());
        }
    }

    /** @return {@code true} si le token est révoqué et encore dans sa période de validité */
    public boolean isBlacklisted(String token) {
        return store.isRevoked(hash(token));
    }

    /** Nombre d'entrées (stockage en mémoire uniquement ; utile pour les tests). */
    int size() {
        return store instanceof InMemoryRevokedTokenStore m ? m.size() : -1;
    }

    public String storeName() {
        return store.name();
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
