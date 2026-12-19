package com.smartcampus.smartcampus.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Sprint 5 — RM-STAT-06 — Tableau de bord de l'Administrateur.
 */
public record AdminDashboardResponse(
        LocalDateTime generatedAt,
        Accounts accounts,
        long bookingsToday,
        long pendingRequests,
        long openReports,
        long failedLogins24h,
        long lockouts7d,
        List<AuditLogResponse> securityAlerts,
        String tokenBlacklistStore
) {
    public record Accounts(long total, long active, long disabled, long locked, long pendingVerification,
                           List<AdminStatsResponse.RoleCount> byRole) {}
}
