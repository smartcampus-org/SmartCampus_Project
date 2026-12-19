package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.NotificationResponse;
import com.smartcampus.smartcampus.entity.Notification;
import com.smartcampus.smartcampus.entity.NotificationType;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.NotificationNotFoundException;
import com.smartcampus.smartcampus.repository.NotificationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Sprint 4 — NOTIF — Centre de notifications.
 * <ul>
 *   <li>RM-NOTIF-01 : une notification n'est visible que par son destinataire (sinon 404).</li>
 *   <li>RM-NOTIF-02 : chaque notification est enregistrée (cloche) <b>et</b> envoyée par email
 *       (MailHog en développement, simulé dans les logs si {@code app.email.enabled=false}).</li>
 *   <li>RM-NOTIF-03 : liste triée de la plus récente à la plus ancienne, compteur de non lues.</li>
 *   <li>RM-NOTIF-04 : « marquer comme lu » sur une notification ou sur toutes.</li>
 *   <li>RM-NOTIF-05 : un échec d'envoi d'email ne bloque jamais l'action métier.</li>
 * </ul>
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    static final int MAX_TITLE   = 150;
    static final int MAX_MESSAGE = 1000;

    private final NotificationRepository notificationRepository;
    private final EmailService           emailService;

    public NotificationService(NotificationRepository notificationRepository,
                               EmailService emailService) {
        this.notificationRepository = notificationRepository;
        this.emailService           = emailService;
    }

    /**
     * Notifie un utilisateur : notification in-app + email.
     *
     * @param link lien interne du frontend (ex : {@code /mes-reservations}), peut être null
     */
    @Transactional
    public void notify(User user, NotificationType type, String title, String message, String link) {
        if (user == null) return;

        Notification n = new Notification();
        n.setUser(user);
        n.setType(type);
        n.setTitle(truncate(title, MAX_TITLE));
        n.setMessage(truncate(message, MAX_MESSAGE));
        n.setLink(link);
        n.setCreatedAt(LocalDateTime.now());
        notificationRepository.save(n);

        // RM-NOTIF-05 — EmailService ne propage jamais d'exception
        try {
            emailService.sendNotification(user.getEmail(), title,
                    "Bonjour " + user.getFirstName() + ",\n\n" + message
                            + "\n\nRetrouvez toutes vos notifications dans SmartCampus (icône 🔔)."
                            + "\n\nL'équipe SmartCampus");
        } catch (Exception e) {
            log.error("[NOTIF] Email non envoyé : {}", e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> findMine(String email, boolean unreadOnly, Pageable pageable) {
        return notificationRepository.findForUser(email, unreadOnly, pageable).map(NotificationService::toResponse);
    }

    @Transactional(readOnly = true)
    public long countUnread(String email) {
        return notificationRepository.countUnread(email);
    }

    /** RM-NOTIF-01 / 04 — Marque une notification comme lue (404 si elle n'est pas à l'utilisateur). */
    @Transactional
    public NotificationResponse markRead(Long id, String email) {
        Notification n = notificationRepository.findById(id)
                .filter(x -> x.getUser().getEmail().equals(email))
                .orElseThrow(() -> new NotificationNotFoundException(id));
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(LocalDateTime.now());
            notificationRepository.save(n);
        }
        return toResponse(n);
    }

    /** RM-NOTIF-04 — Marque toutes les notifications de l'utilisateur comme lues. */
    @Transactional
    public int markAllRead(String email) {
        return notificationRepository.markAllRead(email, LocalDateTime.now());
    }

    static NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getLink(), n.isRead(), n.getCreatedAt(), n.getReadAt());
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
