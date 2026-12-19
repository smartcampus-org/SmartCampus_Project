package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.NotificationResponse;
import com.smartcampus.smartcampus.entity.Notification;
import com.smartcampus.smartcampus.entity.NotificationType;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.NotificationNotFoundException;
import com.smartcampus.smartcampus.repository.NotificationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationService — Sprint 4 NOTIF")
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private EmailService           emailService;

    private NotificationService service;
    private User alice;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository, emailService);
        alice = new User();
        alice.setId(1L);
        alice.setEmail("alice@etu.univ.fr");
        alice.setFirstName("Alice");
    }

    @Test
    @DisplayName("RM-NOTIF-02 : la notification est enregistrée et envoyée par email")
    void notify_savesAndSendsEmail() {
        service.notify(alice, NotificationType.BOOKING_CONFIRMED, "Confirmée", "Votre réservation est confirmée.", "/mes-reservations");

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(alice);
        assertThat(saved.getValue().isRead()).isFalse();
        assertThat(saved.getValue().getLink()).isEqualTo("/mes-reservations");
        verify(emailService).sendNotification(eq("alice@etu.univ.fr"), eq("Confirmée"), contains("Bonjour Alice"));
    }

    @Test
    @DisplayName("RM-NOTIF-05 : un échec d'email ne bloque pas la notification")
    void notify_emailFailure_isSwallowed() {
        doThrow(new RuntimeException("SMTP down")).when(emailService).sendNotification(anyString(), anyString(), anyString());
        assertThatCode(() -> service.notify(alice, NotificationType.ACCOUNT, "t", "m", null)).doesNotThrowAnyException();
        verify(notificationRepository).save(any());
    }

    @Test
    @DisplayName("Un message trop long est tronqué à 1000 caractères")
    void notify_truncatesLongMessage() {
        service.notify(alice, NotificationType.ACCOUNT, "t", "x".repeat(1500), null);
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertThat(saved.getValue().getMessage()).hasSize(1000);
    }

    @Test
    @DisplayName("RM-NOTIF-04 : marquer comme lue sa propre notification")
    void markRead_own() {
        Notification n = new Notification();
        n.setId(5L);
        n.setUser(alice);
        n.setType(NotificationType.ACCOUNT);
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(n));

        NotificationResponse res = service.markRead(5L, "alice@etu.univ.fr");

        assertThat(res.read()).isTrue();
        assertThat(res.readAt()).isNotNull();
    }

    @Test
    @DisplayName("RM-NOTIF-01 : la notification d'un autre utilisateur → 404")
    void markRead_otherUser_isNotFound() {
        Notification n = new Notification();
        n.setId(5L);
        n.setUser(alice);
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> service.markRead(5L, "bob@etu.univ.fr"))
                .isInstanceOf(NotificationNotFoundException.class);
        verify(notificationRepository, never()).save(any());
    }
}
