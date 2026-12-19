package com.smartcampus.smartcampus.dto;

public record UserProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String role,
        /** Sprint 5 — D6 : vrai si l'adresse doit encore être confirmée (compte Admin). */
        boolean emailVerificationPending
) {}