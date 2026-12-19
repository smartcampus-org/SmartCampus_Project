package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.NotificationResponse;
import com.smartcampus.smartcampus.service.NotificationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Sprint 4 — NOTIF — Centre de notifications (cloche) de l'utilisateur connecté.
 * Tous les rôles authentifiés y ont accès, chacun ne voit que ses propres notifications.
 */
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Sprint 4 — Centre de notifications (cloche)")
@SecurityRequirement(name = "bearerAuth")
public class NotificationController {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "Mes notifications", description = "De la plus récente à la plus ancienne (RM-NOTIF-03).")
    @GetMapping
    public ResponseEntity<Page<NotificationResponse>> findMine(
            Authentication authentication,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        return ResponseEntity.ok(notificationService.findMine(authentication.getName(), unreadOnly, pageable));
    }

    @Operation(summary = "Nombre de notifications non lues", description = "Badge de la cloche.")
    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> unreadCount(Authentication authentication) {
        return ResponseEntity.ok(Map.of("count", notificationService.countUnread(authentication.getName())));
    }

    @Operation(summary = "Marquer une notification comme lue (RM-NOTIF-04)")
    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(notificationService.markRead(id, authentication.getName()));
    }

    @Operation(summary = "Tout marquer comme lu (RM-NOTIF-04)")
    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllRead(Authentication authentication) {
        return ResponseEntity.ok(Map.of("updated", notificationService.markAllRead(authentication.getName())));
    }
}
