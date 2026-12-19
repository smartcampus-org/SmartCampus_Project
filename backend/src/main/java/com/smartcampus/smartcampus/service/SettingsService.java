package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.config.SettingKey;
import com.smartcampus.smartcampus.dto.SettingResponse;
import com.smartcampus.smartcampus.dto.SettingsUpdateRequest;
import com.smartcampus.smartcampus.entity.AppSetting;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.repository.AppSettingRepository;

import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Sprint 5 — RM-PARAM — Paramètres réglables par l'Administrateur.
 * <ul>
 *   <li>RM-PARAM-01 : délais D5, quotas et domaines email acceptés.</li>
 *   <li>RM-PARAM-02 : chaque valeur est validée (nombre entier dans ses bornes, liste de domaines
 *       valide avec au moins un domaine) ; une erreur → 400 et rien n'est enregistré.</li>
 *   <li>RM-PARAM-03 : chaque modification est journalisée ({@code SETTINGS_CHANGE}, avant/après).</li>
 *   <li>RM-PARAM-04 : une valeur vide remet la valeur par défaut ({@code application.properties}).</li>
 *   <li>RM-PARAM-05 : la nouvelle valeur s'applique immédiatement (aux nouvelles demandes et au
 *       planificateur d'expiration) ; les autres instances la relisent sous 60 secondes.</li>
 * </ul>
 */
@Service
public class SettingsService {

    static final Duration CACHE_TTL = Duration.ofSeconds(60);
    static final Set<String> ROLES = Set.of("ETUDIANT", "PROFESSEUR", "PERSONNEL", "ADMIN");
    private static final Pattern DOMAIN = Pattern.compile("^(?=.{3,100}$)[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$");

    private final AppSettingRepository repository;
    private final Environment          environment;
    private final AuditService         auditService;

    private volatile Map<String, AppSetting> cache;
    private volatile Instant loadedAt = Instant.EPOCH;

    public SettingsService(AppSettingRepository repository, Environment environment,
                           @Lazy AuditService auditService) {
        this.repository   = repository;
        this.environment  = environment;
        this.auditService = auditService;
    }

    // ── Lecture ─────────────────────────────────────────────────────────────

    public String get(SettingKey key) {
        AppSetting stored = stored().get(key.key());
        return stored != null ? stored.getValue() : defaultValue(key);
    }

    public long getLong(SettingKey key) {
        try {
            return Long.parseLong(get(key).trim());
        } catch (NumberFormatException e) {
            return Long.parseLong(key.fallback());
        }
    }

    /** RM-AUTH-01 — Domaines acceptés (domaine → rôle), dans l'ordre saisi. */
    public Map<String, String> emailDomains() {
        try {
            return parseDomains(get(SettingKey.REGISTRATION_EMAIL_DOMAINS));
        } catch (IllegalArgumentException e) {
            return parseDomains(SettingKey.REGISTRATION_EMAIL_DOMAINS.fallback());
        }
    }

    public String defaultValue(SettingKey key) {
        return environment.getProperty(key.property(), key.fallback());
    }

    @Transactional(readOnly = true)
    public List<SettingResponse> findAll() {
        Map<String, AppSetting> stored = load();
        List<SettingResponse> out = new ArrayList<>();
        for (SettingKey k : SettingKey.values()) {
            AppSetting s = stored.get(k.key());
            boolean integer = k.type() == SettingKey.Type.INTEGER;
            out.add(new SettingResponse(k.key(), k.group(), k.label(), k.description(), k.type().name(),
                    s != null ? s.getValue() : defaultValue(k), defaultValue(k),
                    integer ? k.min() : null, integer ? k.max() : null,
                    s != null, s != null ? s.getUpdatedAt() : null, s != null ? s.getUpdatedBy() : null));
        }
        return out;
    }

    // ── Modification ────────────────────────────────────────────────────────

    /**
     * RM-PARAM-02/03/04 — Valide toutes les valeurs d'abord (tout ou rien), puis enregistre
     * et journalise chaque paramètre qui change réellement.
     */
    @Transactional
    public List<SettingResponse> update(SettingsUpdateRequest request, String adminEmail) {
        Map<SettingKey, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : request.values().entrySet()) {
            SettingKey key = SettingKey.fromKey(e.getKey());
            String raw = e.getValue() == null ? "" : e.getValue().trim();
            normalized.put(key, raw.isEmpty() ? null : normalize(key, raw));
        }

        Map<String, AppSetting> stored = load();
        String reason = request.reason() != null && !request.reason().isBlank() ? request.reason().trim() : null;
        for (Map.Entry<SettingKey, String> e : normalized.entrySet()) {
            SettingKey key = e.getKey();
            String before = get(key);
            String after  = e.getValue() != null ? e.getValue() : defaultValue(key);
            boolean reset = e.getValue() == null || after.equals(defaultValue(key));

            if (reset) {
                if (stored.containsKey(key.key())) repository.deleteById(key.key());
            } else {
                AppSetting s = stored.getOrDefault(key.key(), new AppSetting());
                s.setKey(key.key());
                s.setValue(after);
                s.setUpdatedAt(LocalDateTime.now());
                s.setUpdatedBy(adminEmail);
                repository.save(s);
            }

            if (!before.equals(after)) {
                auditService.log(AuditLog.SETTINGS_CHANGE, adminEmail,
                        "Paramètre « " + key.label() + " » (" + key.key() + ")"
                                + (reset ? " remis à sa valeur par défaut" : "")
                                + (reason != null ? " — motif : " + reason : ""),
                        AuditLog.SUCCESS, key.key() + "=" + before, key.key() + "=" + after);
            }
        }
        invalidate();
        // Si la transaction est annulée, le cache ne doit pas garder les valeurs non enregistrées
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    invalidate();
                }
            });
        }
        return findAll();
    }

    /** RM-PARAM-02 — Valide et met en forme une valeur ; {@link IllegalArgumentException} → 400. */
    static String normalize(SettingKey key, String raw) {
        return switch (key.type()) {
            case INTEGER -> {
                int v;
                try {
                    v = Integer.parseInt(raw);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("« " + key.label() + " » doit être un nombre entier.");
                }
                if (v < key.min() || v > key.max()) {
                    throw new IllegalArgumentException("« " + key.label() + " » doit être compris entre "
                            + key.min() + " et " + key.max() + ".");
                }
                yield Integer.toString(v);
            }
            case DOMAINS -> formatDomains(parseDomains(raw));
        };
    }

    /**
     * Lit « domaine=RÔLE » séparés par des virgules ou des retours à la ligne.
     * Refuse un domaine mal formé, un rôle inconnu, un doublon ou une liste vide.
     */
    static Map<String, String> parseDomains(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String part : raw.split("[,\\n\\r;]+")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            if (eq < 0) throw new IllegalArgumentException("Format attendu : domaine=RÔLE (ex. etu.univ.fr=ETUDIANT) : « " + p + " ».");
            String domain = p.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            if (domain.startsWith("@")) domain = domain.substring(1);
            String role = p.substring(eq + 1).trim().toUpperCase(Locale.ROOT);
            if (!DOMAIN.matcher(domain).matches()) {
                throw new IllegalArgumentException("Domaine invalide : « " + domain + " ».");
            }
            if (!ROLES.contains(role)) {
                throw new IllegalArgumentException("Rôle inconnu pour " + domain + " : « " + role + " ».");
            }
            if (out.putIfAbsent(domain, role) != null) {
                throw new IllegalArgumentException("Le domaine « " + domain + " » apparaît deux fois.");
            }
        }
        if (out.isEmpty()) throw new IllegalArgumentException("Il faut au moins un domaine accepté.");
        return out;
    }

    static String formatDomains(Map<String, String> domains) {
        StringJoiner j = new StringJoiner(",");
        domains.forEach((d, r) -> j.add(d + "=" + r));
        return j.toString();
    }

    // ── Cache ───────────────────────────────────────────────────────────────

    private Map<String, AppSetting> stored() {
        Map<String, AppSetting> c = cache;
        if (c == null || Instant.now().isAfter(loadedAt.plus(CACHE_TTL))) {
            c = load();
        }
        return c;
    }

    private Map<String, AppSetting> load() {
        Map<String, AppSetting> m = new HashMap<>();
        try {
            repository.findAll().forEach(s -> m.put(s.getKey(), s));
        } catch (RuntimeException e) {
            // Base indisponible : on garde les valeurs connues (ou les valeurs par défaut)
            return cache != null ? cache : Map.of();
        }
        cache = m;
        loadedAt = Instant.now();
        return m;
    }

    public void invalidate() {
        cache = null;
    }
}
