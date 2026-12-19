package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.service.AdminUserService;
import com.smartcampus.smartcampus.service.AdminUserService.AccountState;
import com.smartcampus.smartcampus.service.AuditLogQueryService;
import com.smartcampus.smartcampus.service.AuditLogQueryService.Filter;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Sprint 4 — ADMIN — Gestion des utilisateurs, des rôles et journal de sécurité.
 * Toutes les routes {@code /api/admin/**} sont réservées au rôle ADMIN (RM-AUTH-14, SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration", description = "Sprint 4 — Utilisateurs, rôles et journal de sécurité (ADMIN)")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminUserService     adminUserService;
    private final AuditLogQueryService auditLogQueryService;

    public AdminController(AdminUserService adminUserService, AuditLogQueryService auditLogQueryService) {
        this.adminUserService     = adminUserService;
        this.auditLogQueryService = auditLogQueryService;
    }

    // ── Utilisateurs ─────────────────────────────────────────────────────────

    @Operation(summary = "Liste des utilisateurs (RM-ADM-01)",
               description = "q : nom ou email ; role ; state : ACTIF, DESACTIVE ou VERROUILLE.")
    @GetMapping("/users")
    public ResponseEntity<Page<AdminUserResponse>> users(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) AccountState state,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clamp(size),
                Sort.by("lastName").ascending().and(Sort.by("firstName").ascending()));
        return ResponseEntity.ok(adminUserService.search(q, role, state, pageable));
    }

    @Operation(summary = "Ajouter un utilisateur (RM-AUTH-03)",
               description = "Seul l'Admin crée des comptes. Le domaine de l'e-mail doit être accepté (RM-AUTH-02) ; "
                           + "sans rôle, il est déduit du domaine (RM-AUTH-01). L'utilisateur reçoit un lien "
                           + "d'activation (72 h) pour choisir son mot de passe : l'Admin ne le connaît jamais (RM-ADM-02).")
    @PostMapping("/users")
    public ResponseEntity<AdminUserResponse> createUser(@Valid @RequestBody CreateUserRequest request,
                                                        Authentication authentication) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(adminUserService.create(request, authentication.getName()));
    }

    @Operation(summary = "Fiche d'un utilisateur (RM-ADM-01)")
    @GetMapping("/users/{id}")
    public ResponseEntity<AdminUserDetailResponse> user(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getDetail(id));
    }

    @Operation(summary = "Désactiver un compte (RM-ADM-04/05)")
    @PatchMapping("/users/{id}/disable")
    public ResponseEntity<AdminUserResponse> disable(@PathVariable Long id,
                                                     @Valid @RequestBody(required = false) AccountActionRequest body,
                                                     Authentication authentication) {
        return ResponseEntity.ok(adminUserService.disable(id, reason(body), authentication.getName()));
    }

    @Operation(summary = "Réactiver un compte")
    @PatchMapping("/users/{id}/enable")
    public ResponseEntity<AdminUserResponse> enable(@PathVariable Long id,
                                                    @Valid @RequestBody(required = false) AccountActionRequest body,
                                                    Authentication authentication) {
        return ResponseEntity.ok(adminUserService.enable(id, reason(body), authentication.getName()));
    }

    @Operation(summary = "Déverrouiller un compte (RM-ADM-06)")
    @PatchMapping("/users/{id}/unlock")
    public ResponseEntity<AdminUserResponse> unlock(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(adminUserService.unlock(id, authentication.getName()));
    }

    @Operation(summary = "Envoyer un lien de réinitialisation du mot de passe (RM-ADM-02)")
    @PostMapping("/users/{id}/reset-password-link")
    public ResponseEntity<Map<String, String>> resetLink(@PathVariable Long id, Authentication authentication) {
        adminUserService.sendPasswordResetLink(id, authentication.getName());
        return ResponseEntity.ok(Map.of("message", "Lien de réinitialisation envoyé (valable 30 minutes)."));
    }

    // ── Rôles ────────────────────────────────────────────────────────────────

    @Operation(summary = "Rôles disponibles")
    @GetMapping("/roles")
    public ResponseEntity<List<String>> roles() {
        return ResponseEntity.ok(AdminUserService.ROLES);
    }

    @Operation(summary = "Changer le rôle d'un utilisateur (RM-AUTH-12/13/14, RM-ADM-03)",
               description = "Interdit sur son propre compte ; journalisé ; sessions de l'utilisateur coupées ; "
                           + "il reste toujours au moins un Admin actif.")
    @PatchMapping("/users/{id}/role")
    public ResponseEntity<AdminUserResponse> changeRole(@PathVariable Long id,
                                                        @Valid @RequestBody RoleChangeRequest request,
                                                        Authentication authentication) {
        return ResponseEntity.ok(adminUserService.changeRole(id, request, authentication.getName()));
    }

    // ── Journal de sécurité ──────────────────────────────────────────────────

    @Operation(summary = "Journal de sécurité (RM-LOG-01/02)",
               description = "Filtres : eventType, email (contient), outcome (SUCCESS/FAILURE), from, to (AAAA-MM-JJ).")
    @GetMapping("/audit-logs")
    public ResponseEntity<Page<AuditLogResponse>> auditLogs(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "50") int size) {
        Filter filter = filter(eventType, email, outcome, from, to);
        return ResponseEntity.ok(auditLogQueryService.search(filter, PageRequest.of(Math.max(page, 0), clamp(size))));
    }

    @Operation(summary = "Types d'événements présents dans le journal")
    @GetMapping("/audit-logs/event-types")
    public ResponseEntity<List<String>> eventTypes() {
        return ResponseEntity.ok(auditLogQueryService.eventTypes());
    }

    @Operation(summary = "Exporter le journal filtré en CSV (RM-LOG-03/04)")
    @GetMapping(value = "/audit-logs/export", produces = "text/csv")
    public void exportAuditLogs(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"smartcampus_journal_securite.csv\"");
        try (PrintWriter writer = response.getWriter()) {
            auditLogQueryService.exportCsv(filter(eventType, email, outcome, from, to), writer,
                    authentication.getName());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static Filter filter(String eventType, String email, String outcome, LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin.");
        }
        LocalDateTime start = from != null ? from.atStartOfDay() : null;
        LocalDateTime end   = to   != null ? to.plusDays(1).atStartOfDay().minusNanos(1) : null;
        return new Filter(eventType, email, outcome, start, end);
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private static String reason(AccountActionRequest body) {
        return body != null ? body.reason() : null;
    }
}
