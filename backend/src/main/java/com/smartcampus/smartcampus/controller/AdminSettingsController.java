package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.AdminDashboardResponse;
import com.smartcampus.smartcampus.dto.AdminStatsResponse;
import com.smartcampus.smartcampus.dto.SettingResponse;
import com.smartcampus.smartcampus.dto.SettingsUpdateRequest;
import com.smartcampus.smartcampus.service.SettingsService;
import com.smartcampus.smartcampus.service.StatisticsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Sprint 5 — Épic ADM — Paramètres, statistiques et tableau de bord de l'Administrateur.
 * Routes {@code /api/admin/**} réservées au rôle ADMIN (SecurityConfig).
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration — pilotage", description = "Sprint 5 — Paramètres, statistiques, tableau de bord (ADMIN)")
@SecurityRequirement(name = "bearerAuth")
public class AdminSettingsController {

    private final SettingsService   settingsService;
    private final StatisticsService statisticsService;

    public AdminSettingsController(SettingsService settingsService, StatisticsService statisticsService) {
        this.settingsService   = settingsService;
        this.statisticsService = statisticsService;
    }

    @Operation(summary = "Paramètres réglables (RM-PARAM-01)",
               description = "Délais de réservation, quotas et domaines email acceptés, avec leur valeur par défaut.")
    @GetMapping("/settings")
    public ResponseEntity<List<SettingResponse>> settings() {
        return ResponseEntity.ok(settingsService.findAll());
    }

    @Operation(summary = "Modifier des paramètres (RM-PARAM-02 à 05)",
               description = "Tout ou rien : une valeur invalide → 400 et rien n'est enregistré. "
                       + "Une valeur vide remet la valeur par défaut. Chaque changement est journalisé.")
    @PutMapping("/settings")
    public ResponseEntity<List<SettingResponse>> updateSettings(@Valid @RequestBody SettingsUpdateRequest request,
                                                                Authentication authentication) {
        return ResponseEntity.ok(settingsService.update(request, authentication.getName()));
    }

    @Operation(summary = "Statistiques sur une période (RM-STAT-01 à 05)",
               description = "from / to au format AAAA-MM-JJ, bornes incluses ; par défaut les 30 derniers jours, "
                       + "366 jours au plus.")
    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(statisticsService.stats(from, to));
    }

    @Operation(summary = "Tableau de bord de l'Administrateur (RM-STAT-06)")
    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardResponse> dashboard() {
        return ResponseEntity.ok(statisticsService.dashboard());
    }
}
