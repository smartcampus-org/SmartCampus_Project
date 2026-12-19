package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.entity.NotificationType;

import java.time.LocalDateTime;

/**
 * Sprint 4 — NOTIF — Notification renvoyée au frontend (cloche).
 */
public record NotificationResponse(
        Long             id,
        NotificationType type,
        String           title,
        String           message,
        String           link,
        boolean          read,
        LocalDateTime    createdAt,
        LocalDateTime    readAt
) {}
