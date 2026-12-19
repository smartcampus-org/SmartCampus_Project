package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.ReportMaintenanceRequest;
import com.smartcampus.smartcampus.dto.ReportRequest;
import com.smartcampus.smartcampus.dto.ReportResponse;
import com.smartcampus.smartcampus.dto.ReportStatusRequest;
import com.smartcampus.smartcampus.entity.ReportStatus;
import com.smartcampus.smartcampus.service.ReportService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Sprint 4 — SIGNAL — Signalement de problèmes dans les salles.
 * Les droits par rôle sont posés dans {@code SecurityConfig} (RM-REP-01).
 */
@RestController
@RequestMapping("/api/reports")
@Tag(name = "Signalements", description = "Sprint 4 — Problèmes signalés dans les salles")
@SecurityRequirement(name = "bearerAuth")
public class ReportController {

    private static final int MAX_PAGE_SIZE = 50;

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @Operation(summary = "Signaler un problème (Étudiant, Professeur)")
    @PostMapping
    public ResponseEntity<ReportResponse> create(@Valid @RequestBody ReportRequest request,
                                                 Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.create(request, authentication.getName()));
    }

    @Operation(summary = "Mes signalements (Étudiant, Professeur)")
    @GetMapping("/my")
    public ResponseEntity<Page<ReportResponse>> findMine(Authentication authentication,
                                                         @RequestParam(defaultValue = "0")  int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reportService.findMine(authentication.getName(), pageable(page, size)));
    }

    @Operation(summary = "Signalements à traiter (Personnel)",
               description = "Sans statut : OUVERT et EN_COURS, les plus anciens d'abord.")
    @GetMapping
    public ResponseEntity<Page<ReportResponse>> findForStaff(@RequestParam(required = false) ReportStatus status,
                                                             @RequestParam(required = false) Long roomId,
                                                             @RequestParam(defaultValue = "0")  int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reportService.findForStaff(status, roomId, pageable(page, size)));
    }

    @Operation(summary = "Détail d'un signalement (auteur ou Personnel)")
    @GetMapping("/{id}")
    public ResponseEntity<ReportResponse> findById(@PathVariable Long id, Authentication authentication) {
        boolean staff = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_PERSONNEL".equals(a.getAuthority()));
        return ResponseEntity.ok(reportService.findById(id, authentication.getName(), staff));
    }

    @Operation(summary = "Changer le statut d'un signalement (Personnel)", description = "RM-REP-04 / RM-REP-05")
    @PatchMapping("/{id}/status")
    public ResponseEntity<ReportResponse> changeStatus(@PathVariable Long id,
                                                       @Valid @RequestBody ReportStatusRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(reportService.changeStatus(id, request, authentication.getName()));
    }

    @Operation(summary = "Mettre la salle en maintenance depuis le signalement (Personnel)",
               description = "RM-REP-06 — 409 avec confirmationRequired=true s'il y a des réservations futures.")
    @PostMapping("/{id}/maintenance")
    public ResponseEntity<ReportResponse> maintenance(@PathVariable Long id,
                                                      @RequestBody(required = false) ReportMaintenanceRequest request,
                                                      Authentication authentication) {
        return ResponseEntity.ok(reportService.putRoomInMaintenance(id, request, authentication.getName()));
    }

    @Operation(summary = "Marquer l'équipement du signalement en panne (Personnel)",
               description = "RM-REP-08 — L'équipement passe hors service, la salle reste réservable. "
                       + "Il repasse en service quand le signalement est résolu (RM-REP-09).")
    @PostMapping("/{id}/equipment-out-of-order")
    public ResponseEntity<ReportResponse> equipmentOutOfOrder(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(reportService.markEquipmentOutOfOrder(id, authentication.getName()));
    }

    private static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }
}
