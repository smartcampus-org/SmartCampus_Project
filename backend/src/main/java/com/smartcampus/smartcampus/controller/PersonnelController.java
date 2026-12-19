package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.StaffDashboardResponse;
import com.smartcampus.smartcampus.service.StaffDashboardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes du Personnel ({@code /api/personnel/**} réservé au rôle PERSONNEL dans SecurityConfig).
 */
@RestController
@RequestMapping("/api/personnel")
@Tag(name = "Personnel", description = "Sprint 5 — Tableau de bord du Personnel")
@SecurityRequirement(name = "bearerAuth")
public class PersonnelController {

    private final StaffDashboardService dashboardService;

    public PersonnelController(StaffDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Vue du jour (Personnel)",
               description = "RM-PERS-01 — Demandes à traiter, planning du jour, salles occupées maintenant, "
                       + "salles en maintenance, signalements ouverts, équipements en panne.")
    @GetMapping("/dashboard")
    public ResponseEntity<StaffDashboardResponse> dashboard() {
        return ResponseEntity.ok(dashboardService.today());
    }
}
