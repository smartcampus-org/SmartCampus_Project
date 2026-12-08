package com.smartcampus.smartcampus.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Long   userId,
        String email,
        String role,
        String firstName,
        String lastName
) {}
