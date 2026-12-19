package com.smartcampus.smartcampus.dto;

import java.util.List;

/**
 * Sprint 4 — ADMIN — Fiche utilisateur : compte, nombre de réservations et dernières actions.
 */
public record AdminUserDetailResponse(
        AdminUserResponse      user,
        long                   bookingsCount,
        List<AuditLogResponse> recentActivity
) {}
