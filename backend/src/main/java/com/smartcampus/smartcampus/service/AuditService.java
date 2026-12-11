package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.repository.AuditLogRepository;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * SC-94 / RM-SEC-04 / RM-SEC-05 / RM-SEC-06 — Service d'enregistrement des événements d'audit.
 * <p>
 * <ul>
 *   <li>RM-SEC-04 : journalise toutes les actions sensibles (login, logout, register, etc.)</li>
 *   <li>RM-SEC-05 : chaque entrée contient utilisateur, action, date/heure, IP, état avant/après</li>
 *   <li>RM-SEC-06 : les e-mails sont masqués dans les logs console (a***@domain.fr)</li>
 * </ul>
 * Les appels sont asynchrones pour ne pas impacter les performances des endpoints.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    // ── API principale ───────────────────────────────────────────────────────

    /**
     * Enregistre un événement d'audit simple (sans état avant/après).
     */
    @Async
    public void log(String eventType, String email, String details, String outcome) {
        log(eventType, email, details, outcome, null, null);
    }

    /**
     * RM-SEC-05 — Enregistre un événement d'audit avec état avant et après.
     *
     * @param eventType   type d'événement (LOGIN_SUCCESS, ACCOUNT_LOCKED, etc.)
     * @param email       e-mail de l'utilisateur concerné
     * @param details     message descriptif lisible
     * @param outcome     SUCCESS ou FAILURE
     * @param beforeState état de l'entité avant l'action (null si non applicable)
     * @param afterState  état de l'entité après l'action (null si non applicable)
     */
    @Async
    public void log(String eventType, String email, String details, String outcome,
                    String beforeState, String afterState) {
        try {
            AuditLog entry = new AuditLog();
            entry.setEventType(eventType);
            entry.setEmail(email);
            entry.setDetails(details);
            entry.setOutcome(outcome);
            entry.setBeforeState(beforeState);
            entry.setAfterState(afterState);
            entry.setIpAddress(resolveClientIp());

            auditLogRepository.save(entry);

            // RM-SEC-06 : masquer l'email dans les logs console
            log.info("[AUDIT] {} | {} | {} | {}",
                    eventType, maskEmail(email), outcome, details);

        } catch (Exception e) {
            log.error("[AUDIT] Échec d'enregistrement : {}", e.getMessage());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    /**
     * Récupère l'IP réelle du client en tenant compte des proxies
     * (en-tête X-Forwarded-For).
     */
    private String resolveClientIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return "unknown";

            HttpServletRequest request = attrs.getRequest();
            String xForwardedFor = request.getHeader("X-Forwarded-For");

            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                return xForwardedFor.split(",")[0].trim();
            }
            return request.getRemoteAddr();

        } catch (Exception e) {
            return "unknown";
        }
    }

    /**
     * RM-SEC-06 — Masque un email pour les logs console.
     * Exemple : "alice.dupont@etu.univ.fr" → "a***@etu.univ.fr"
     */
    static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        int at = email.indexOf('@');
        String local  = email.substring(0, at);
        String domain = email.substring(at);
        if (local.isEmpty()) return "***" + domain;
        return local.charAt(0) + "***" + domain;
    }
}
