package com.smartcampus.smartcampus.dto;

import java.time.LocalDateTime;

/**
 * Sprint 4 — ADMIN — Ligne de la liste des utilisateurs.
 * {@code locked} est l'état effectif (un verrouillage expiré vaut false).
 */
public record AdminUserResponse(
        Long          id,
        String        firstName,
        String        lastName,
        String        email,
        String        role,
        boolean       enabled,
        boolean       locked,
        LocalDateTime lockedUntil,
        int           failedLoginAttempts,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        /** Sprint 5 — D6 : compte Admin dont l'adresse n'est pas encore confirmée. */
        boolean       emailVerificationPending
) {}
