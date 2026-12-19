package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.exception.InvalidEmailDomainException;

import java.util.Locale;
import java.util.Map;

/**
 * RM-AUTH-01 / RM-AUTH-02 — Domaines e-mail institutionnels et rôle suggéré.
 * <p>
 * Depuis la version finale, il n'y a plus d'inscription publique : seul l'Administrateur crée
 * les comptes (RM-AUTH-03). Cette règle sert à :
 * <ul>
 *   <li>refuser toute adresse dont le domaine n'est pas accepté (RM-AUTH-02) ;</li>
 *   <li>proposer un rôle par défaut quand l'Admin n'en choisit pas (RM-AUTH-01).</li>
 * </ul>
 * Correspondance (réglable par l'Admin, RM-PARAM) :
 * <ul>
 *   <li>{@code @etu.univ.fr}             → ETUDIANT</li>
 *   <li>{@code xxx@univ.fr}              → PROFESSEUR ; préfixe {@code personnel.} → PERSONNEL</li>
 *   <li>{@code @admin.univ.fr}           → ADMIN</li>
 *   <li>{@code admin@ / personnel@ / professeur@smartcampus.ma} → rôle historique ;
 *       autre adresse {@code @smartcampus.ma} → ETUDIANT</li>
 * </ul>
 */
public final class EmailDomainPolicy {

    /** Domaines acceptés par défaut (avant tout réglage de l'Administrateur). */
    public static final Map<String, String> DEFAULT_DOMAINS = Map.of(
            "etu.univ.fr",    "ETUDIANT",
            "univ.fr",        "PROFESSEUR",
            "admin.univ.fr",  "ADMIN",
            "smartcampus.ma", "ETUDIANT");

    private EmailDomainPolicy() {}

    /** RM-AUTH-01 / 02 avec les domaines par défaut. */
    public static String resolveRole(String email) {
        return resolveRole(email, DEFAULT_DOMAINS);
    }

    /**
     * @return le rôle suggéré par l'adresse (ETUDIANT, PROFESSEUR, PERSONNEL, ADMIN)
     * @throws InvalidEmailDomainException si le domaine n'est pas accepté (RM-AUTH-02)
     */
    public static String resolveRole(String email, Map<String, String> domains) {
        if (email == null || email.indexOf('@') < 1) throw new InvalidEmailDomainException(String.valueOf(email));

        String lower  = email.trim().toLowerCase(Locale.ROOT);
        String local  = lower.substring(0, lower.lastIndexOf('@'));
        String domain = lower.substring(lower.lastIndexOf('@') + 1);

        String base = domains.get(domain);
        if (base == null) throw new InvalidEmailDomainException(email);   // RM-AUTH-02

        if ("smartcampus.ma".equals(domain)) {
            switch (local) {
                case "admin":      return "ADMIN";
                case "personnel":  return "PERSONNEL";
                case "professeur": return "PROFESSEUR";
                default:           break;
            }
        }
        if ("PROFESSEUR".equals(base) && local.startsWith("personnel.")) return "PERSONNEL";
        return base;
    }
}
