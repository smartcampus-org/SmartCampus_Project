package com.smartcampus.smartcampus.service;

import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RM-AUTH-07 — Blacklist JWT côté serveur.
 * <p>
 * Implémentation actuelle : stockage <strong>en mémoire</strong> (ConcurrentHashMap).
 * Les entrées sont auto-purgées à l'expiration naturelle du token pour éviter
 * les fuites mémoire sur une instance de longue durée.
 *
 * <h3>⚠️ Limites connues</h3>
 * <ul>
 *   <li><strong>Perte au redémarrage</strong> : les tokens blacklistés sont perdus
 *       si l'application redémarre. Un utilisateur déconnecté peut se reconnecter
 *       avec son ancien token jusqu'à son expiration naturelle (30 min).</li>
 *   <li><strong>Non partagé entre instances</strong> : en cas de scaling horizontal
 *       (plusieurs instances de l'application), chaque instance a sa propre blacklist.
 *       Un token révoqué sur l'instance A reste valide sur l'instance B.</li>
 * </ul>
 *
 * <h3>TODO Sprint 5</h3>
 * Migrer vers <strong>Redis</strong> (partagé, persistant, TTL natif) ou une table BDD
 * {@code invalidated_tokens(token_hash, expires_at)} avec nettoyage planifié.
 *
 * @see JwtService#revokeToken(String)
 * @see JwtService#isTokenValid(String)
 */
@Service
public class TokenBlacklistService {

    /** Clé = token brut (ou hash), valeur = instant d'expiration naturelle. */
    private final Map<String, Instant> blacklist = new ConcurrentHashMap<>();

    /**
     * Ajoute un token à la blacklist jusqu'à son expiration naturelle.
     * Déclenche une purge des entrées expirées à chaque ajout.
     *
     * @param token  le JWT brut à révoquer
     * @param claims les claims extraits du token (pour récupérer la date d'expiration)
     */
    public void blacklist(String token, Claims claims) {
        Date exp = claims.getExpiration();
        if (exp != null) {
            blacklist.put(token, exp.toInstant());
            purgeExpired();
        }
    }

    /**
     * Vérifie si un token est révoqué.
     * <p>
     * Si le token est dans la blacklist mais a expiré naturellement, il est
     * retiré de la blacklist (il sera de toute façon rejeté par la validation
     * d'expiration JWT).
     *
     * @param token le JWT brut à vérifier
     * @return {@code true} si le token est révoqué et encore dans sa période de validité
     */
    public boolean isBlacklisted(String token) {
        Instant exp = blacklist.get(token);
        if (exp == null) return false;
        if (Instant.now().isAfter(exp)) {
            blacklist.remove(token);
            return false;
        }
        return true;
    }

    /**
     * Supprime les entrées expirées de la blacklist.
     * Appelé automatiquement à chaque {@link #blacklist(String, Claims)}.
     */
    private void purgeExpired() {
        Instant now = Instant.now();
        blacklist.entrySet().removeIf(e -> now.isAfter(e.getValue()));
    }

    /**
     * Retourne le nombre d'entrées actuellement dans la blacklist (utile pour les tests).
     */
    int size() {
        return blacklist.size();
    }
}
