package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

/**
 * Sprint 4 — NOTIF — Accès aux notifications d'un utilisateur.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** RM-NOTIF-03 — De la plus récente à la plus ancienne. */
    @Query("""
        SELECT n FROM Notification n
        WHERE n.user.email = :email
          AND (:unreadOnly = false OR n.read = false)
        ORDER BY n.createdAt DESC, n.id DESC
        """)
    Page<Notification> findForUser(@Param("email") String email,
                                   @Param("unreadOnly") boolean unreadOnly,
                                   Pageable pageable);

    @Query("SELECT COUNT(n) FROM Notification n WHERE n.user.email = :email AND n.read = false")
    long countUnread(@Param("email") String email);

    /** RM-NOTIF-04 — « Tout marquer comme lu ». */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Notification n SET n.read = true, n.readAt = :now
        WHERE n.read = false AND n.user.id = (SELECT u.id FROM User u WHERE u.email = :email)
        """)
    int markAllRead(@Param("email") String email, @Param("now") LocalDateTime now);
}
