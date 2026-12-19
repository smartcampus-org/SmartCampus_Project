package com.smartcampus.smartcampus.dto;

import java.time.LocalDateTime;

/**
 * Sprint 4 — ADMIN — Entrée du journal de sécurité (RM-SEC-05).
 */
public record AuditLogResponse(
        Long          id,
        LocalDateTime createdAt,
        String        eventType,
        String        email,
        String        ipAddress,
        String        outcome,
        String        details,
        String        beforeState,
        String        afterState
) {}
