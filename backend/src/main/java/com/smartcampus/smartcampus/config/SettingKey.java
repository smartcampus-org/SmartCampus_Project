package com.smartcampus.smartcampus.config;

/**
 * Sprint 5 — RM-PARAM-01 — Paramètres réglables par l'Administrateur.
 * <p>
 * Chaque paramètre a une clé stable (enregistrée en base), la propriété Spring qui donne sa
 * valeur par défaut, un type et, pour les nombres, ses bornes.
 */
public enum SettingKey {

    // ── D5 — Délais des demandes de réservation ─────────────────────────────
    BOOKING_PENDING_MAX_HOURS("booking.pending-max-hours", "app.booking.pending-max-hours", "24",
            Type.INTEGER, 1, 168, "Délais",
            "Expiration d'une demande en attente",
            "Une demande d'étudiant non traitée expire ce nombre d'heures après sa création."),
    BOOKING_EXPIRE_BEFORE_START_HOURS("booking.expire-before-start-hours", "app.booking.expire-before-start-hours", "2",
            Type.INTEGER, 0, 48, "Délais",
            "Expiration avant le début du créneau",
            "Une demande en attente expire aussi ce nombre d'heures avant le début du créneau."),
    BOOKING_STUDENT_MIN_NOTICE_HOURS("booking.student-min-notice-hours", "app.booking.student-min-notice-hours", "4",
            Type.INTEGER, 0, 168, "Délais",
            "Délai minimum d'une demande étudiante",
            "Un étudiant doit réserver au moins ce nombre d'heures avant le début du créneau."),

    // ── Quotas ───────────────────────────────────────────────────────────────
    QUOTA_STUDENT_MAX_PENDING("quota.student-max-pending", "app.quota.student-max-pending", "3",
            Type.INTEGER, 1, 50, "Quotas",
            "Demandes en attente par étudiant",
            "Nombre maximum de demandes en attente, à venir, pour un même étudiant."),
    QUOTA_MAX_ACTIVE_BOOKINGS("quota.max-active-bookings", "app.quota.max-active-bookings", "10",
            Type.INTEGER, 1, 200, "Quotas",
            "Réservations à venir par utilisateur",
            "Nombre maximum de réservations à venir (en attente ou confirmées) pour un étudiant ou un professeur. "
                    + "Le Personnel n'est pas limité."),
    QUOTA_MAX_BOOKING_HOURS("quota.max-booking-hours", "app.quota.max-booking-hours", "8",
            Type.INTEGER, 1, 24, "Quotas",
            "Durée maximale d'une réservation (heures)",
            "Durée maximale d'un créneau pour un étudiant ou un professeur. Le Personnel n'est pas limité."),

    // ── RM-AUTH-01 / 02 — Domaines email acceptés pour les comptes ──────────
    REGISTRATION_EMAIL_DOMAINS("registration.email-domains", "app.registration.email-domains",
            "etu.univ.fr=ETUDIANT,univ.fr=PROFESSEUR,admin.univ.fr=ADMIN,smartcampus.ma=ETUDIANT",
            Type.DOMAINS, 0, 0, "Comptes",
            "Domaines email acceptés",
            "Chaque domaine accepté et le rôle proposé quand l'Admin crée un compte. Sur un domaine « Professeur », "
                    + "le préfixe personnel. donne le rôle Personnel. Sur smartcampus.ma, les adresses "
                    + "admin@, personnel@ et professeur@ gardent leur rôle historique.");

    public enum Type { INTEGER, DOMAINS }

    private final String key;
    private final String property;
    private final String fallback;
    private final Type   type;
    private final int    min;
    private final int    max;
    private final String group;
    private final String label;
    private final String description;

    SettingKey(String key, String property, String fallback, Type type, int min, int max,
               String group, String label, String description) {
        this.key = key;
        this.property = property;
        this.fallback = fallback;
        this.type = type;
        this.min = min;
        this.max = max;
        this.group = group;
        this.label = label;
        this.description = description;
    }

    public String key()         { return key; }
    public String property()    { return property; }
    public String fallback()    { return fallback; }
    public Type   type()        { return type; }
    public int    min()         { return min; }
    public int    max()         { return max; }
    public String group()       { return group; }
    public String label()       { return label; }
    public String description() { return description; }

    public static SettingKey fromKey(String key) {
        for (SettingKey k : values()) {
            if (k.key.equals(key)) return k;
        }
        throw new IllegalArgumentException("Paramètre inconnu : " + key);
    }
}
