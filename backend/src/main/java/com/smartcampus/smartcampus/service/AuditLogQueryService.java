package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.AuditLogResponse;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.repository.AuditLogRepository;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sprint 4 — ADMIN — Journal de sécurité (lecture seule).
 * <ul>
 *   <li>RM-LOG-01 : filtres combinables : type d'événement, email (contient), résultat, période.</li>
 *   <li>RM-LOG-02 : du plus récent au plus ancien.</li>
 *   <li>RM-LOG-03 : export CSV des résultats filtrés (UTF-8 avec BOM, séparateur « ; »),
 *       limité à {@value #EXPORT_LIMIT} lignes ; protégé contre l'injection de formules.</li>
 *   <li>RM-LOG-04 : chaque export est lui-même journalisé.</li>
 *   <li>RM-LOG-05 : le journal n'est ni modifiable ni supprimable par l'API.</li>
 * </ul>
 */
@Service
public class AuditLogQueryService {

    public static final int EXPORT_LIMIT = 10_000;
    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditLogRepository auditLogRepository;
    private final AuditService       auditService;

    public AuditLogQueryService(AuditLogRepository auditLogRepository, AuditService auditService) {
        this.auditLogRepository = auditLogRepository;
        this.auditService       = auditService;
    }

    /** Filtres du journal (tous facultatifs). */
    public record Filter(String eventType, String email, String outcome,
                         LocalDateTime from, LocalDateTime to) {}

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> search(Filter filter, Pageable pageable) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return auditLogRepository.findAll(spec(filter), sorted).map(AuditLogQueryService::toResponse);
    }

    @Transactional(readOnly = true)
    public List<String> eventTypes() {
        return auditLogRepository.findDistinctEventTypes();
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> recentFor(String email) {
        return auditLogRepository.findTop10ByEmailOrderByCreatedAtDesc(email).stream()
                .map(AuditLogQueryService::toResponse).toList();
    }

    /** RM-LOG-03 / 04 — Écrit le CSV filtré et journalise l'export. */
    @Transactional(readOnly = true)
    public int exportCsv(Filter filter, PrintWriter writer, String actorEmail) {
        List<AuditLog> rows = auditLogRepository.findAll(spec(filter),
                PageRequest.of(0, EXPORT_LIMIT, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .getContent();

        writer.write('\uFEFF');
        writer.println(String.join(";", "ID", "Date", "Événement", "Utilisateur", "IP", "Résultat",
                "Détails", "État avant", "État après"));
        for (AuditLog a : rows) {
            writer.println(String.join(";",
                    String.valueOf(a.getId()),
                    a.getCreatedAt() != null ? a.getCreatedAt().format(CSV_DATE) : "",
                    csv(a.getEventType()), csv(a.getEmail()), csv(a.getIpAddress()), csv(a.getOutcome()),
                    csv(a.getDetails()), csv(a.getBeforeState()), csv(a.getAfterState())));
        }
        writer.flush();

        auditService.log("AUDIT_EXPORT", actorEmail,
                "Export CSV du journal de sécurité (" + rows.size() + " lignes)", AuditLog.SUCCESS);
        return rows.size();
    }

    /** Échappe une valeur CSV et neutralise les formules (=, +, -, @) pour Excel. */
    static String csv(String value) {
        if (value == null) return "";
        String v = value.replace("\r", " ").replace("\n", " ");
        if (!v.isEmpty() && "=+-@\t".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(";") || v.contains("\"")) v = "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }

    static Specification<AuditLog> spec(Filter f) {
        return (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f != null) {
                if (f.eventType() != null && !f.eventType().isBlank()) {
                    p.add(cb.equal(root.get("eventType"), f.eventType().trim()));
                }
                if (f.email() != null && !f.email().isBlank()) {
                    p.add(cb.like(cb.lower(root.get("email")),
                            "%" + f.email().trim().toLowerCase(Locale.ROOT) + "%"));
                }
                if (f.outcome() != null && !f.outcome().isBlank()) {
                    p.add(cb.equal(root.get("outcome"), f.outcome().trim().toUpperCase(Locale.ROOT)));
                }
                if (f.from() != null) p.add(cb.greaterThanOrEqualTo(root.get("createdAt"), f.from()));
                if (f.to() != null)   p.add(cb.lessThanOrEqualTo(root.get("createdAt"), f.to()));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }

    static AuditLogResponse toResponse(AuditLog a) {
        return new AuditLogResponse(a.getId(), a.getCreatedAt(), a.getEventType(), a.getEmail(),
                a.getIpAddress(), a.getOutcome(), a.getDetails(), a.getBeforeState(), a.getAfterState());
    }
}
