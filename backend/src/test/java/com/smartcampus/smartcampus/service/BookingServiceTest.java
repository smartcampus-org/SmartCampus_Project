package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.config.BookingRules;
import com.smartcampus.smartcampus.dto.BookingRequest;
import com.smartcampus.smartcampus.dto.BookingResponse;
import com.smartcampus.smartcampus.dto.WaitlistRequest;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tests unitaires des règles de réservation (décisions D1, D2, D3, D4, D5, D7, D10).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("BookingService — règles métier des réservations")
class BookingServiceTest {

    @Mock private BookingRepository  bookingRepository;
    @Mock private RoomRepository     roomRepository;
    @Mock private UserRepository     userRepository;
    @Mock private WaitlistRepository waitlistRepository;
    @Mock private AuditService       auditService;
    @Mock private NotificationService notificationService;

    private BookingService service;
    private Room room;
    private User etudiant;
    private User professeur;
    private User personnel;
    private User admin;
    private final AtomicLong ids = new AtomicLong(100);

    @BeforeEach
    void setUp() {
        service = new BookingService(bookingRepository, roomRepository, userRepository,
                waitlistRepository, auditService, notificationService, BookingRules.defaults());

        Building building = new Building();
        building.setId(1L);
        building.setName("Bâtiment A");

        room = new Room();
        room.setId(10L);
        room.setRoomNumber("A201");
        room.setName("Salle de cours 1");
        room.setCapacity(40);
        room.setBuilding(building);
        room.setStatus(RoomStatus.DISPONIBLE);

        etudiant   = user(1L, "etu@etu.univ.fr", "ETUDIANT");
        professeur = user(2L, "prof.x@univ.fr", "PROFESSEUR");
        personnel  = user(3L, "personnel.y@univ.fr", "PERSONNEL");
        admin      = user(4L, "root@admin.univ.fr", "ADMIN");

        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) b.setId(ids.incrementAndGet());
            return b;
        });
        when(waitlistRepository.save(any(WaitlistEntry.class))).thenAnswer(inv -> {
            WaitlistEntry w = inv.getArgument(0);
            if (w.getId() == null) w.setId(ids.incrementAndGet());
            return w;
        });
    }

    private User user(Long id, String email, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFirstName("Prénom");
        u.setLastName("Nom");
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private BookingRequest slotIn(long hoursFromNow, long durationHours) {
        LocalDateTime start = LocalDateTime.now().plusHours(hoursFromNow).withSecond(0).withNano(0);
        return new BookingRequest(10L, start, start.plusHours(durationHours), "Révision");
    }

    private Booking booking(User owner, BookingStatus status, LocalDateTime start) {
        Booking b = new Booking();
        b.setId(ids.incrementAndGet());
        b.setUser(owner);
        b.setRoom(room);
        b.setStartTime(start);
        b.setEndTime(start.plusHours(2));
        b.setStatus(status);
        b.setCreatedAt(LocalDateTime.now());
        when(bookingRepository.findById(b.getId())).thenReturn(Optional.of(b));
        return b;
    }

    // =========================================================================
    @Nested
    @DisplayName("Priorité enseignant sur les demandes étudiantes en attente")
    class TeacherPriority {

        private Booking pendingStudentOn(BookingRequest req) {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, req.startTime());
            when(bookingRepository.findBlocking(eq(10L), any(), any(), isNull())).thenReturn(List.of(b));
            return b;
        }

        @Test
        @DisplayName("Un professeur prend le créneau : la demande étudiante est refusée et l'étudiant notifié")
        void professor_preemptsPendingStudentRequest() {
            BookingRequest req = slotIn(48, 2);
            Booking pending = pendingStudentOn(req);

            BookingResponse res = service.create(req, professeur.getEmail());

            assertThat(res.status()).isEqualTo(BookingStatus.CONFIRMEE);
            assertThat(pending.getStatus()).isEqualTo(BookingStatus.REFUSEE);
            assertThat(pending.getDecisionReason()).isEqualTo(BookingService.PRIORITY_REASON);
            assertThat(pending.getDecidedBy()).isEqualTo(professeur.getEmail());
            verify(notificationService).notify(eq(etudiant), eq(NotificationType.BOOKING_REJECTED),
                    anyString(), contains("priorité"), anyString());
        }

        @Test
        @DisplayName("Le Personnel est aussi prioritaire (comme pour la liste d'attente D2)")
        void staff_preemptsPendingStudentRequest() {
            BookingRequest req = slotIn(48, 2);
            Booking pending = pendingStudentOn(req);

            assertThat(service.create(req, personnel.getEmail()).status()).isEqualTo(BookingStatus.CONFIRMEE);
            assertThat(pending.getStatus()).isEqualTo(BookingStatus.REFUSEE);
        }

        @Test
        @DisplayName("Un étudiant ne passe pas devant un autre étudiant → 409")
        void student_cannotPreemptStudent() {
            BookingRequest req = slotIn(48, 2);
            Booking pending = pendingStudentOn(req);

            assertThatThrownBy(() -> service.create(req, etudiant.getEmail()))
                    .isInstanceOf(BookingConflictException.class);
            assertThat(pending.getStatus()).isEqualTo(BookingStatus.EN_ATTENTE);
        }

        @Test
        @DisplayName("Une réservation étudiante déjà CONFIRMEE n'est jamais retirée → 409")
        void confirmedStudentBooking_isKept() {
            BookingRequest req = slotIn(48, 2);
            Booking confirmed = booking(etudiant, BookingStatus.CONFIRMEE, req.startTime());
            when(bookingRepository.findBlocking(eq(10L), any(), any(), isNull())).thenReturn(List.of(confirmed));

            assertThatThrownBy(() -> service.create(req, professeur.getEmail()))
                    .isInstanceOf(BookingConflictException.class);
            assertThat(confirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("Créneau pris à la fois par une demande étudiante et un enseignant → 409, rien n'est refusé")
        void mixedBlocking_refusesWithoutTouchingRequests() {
            BookingRequest req = slotIn(48, 2);
            Booking pending = booking(etudiant, BookingStatus.EN_ATTENTE, req.startTime());
            Booking prof = booking(personnel, BookingStatus.CONFIRMEE, req.startTime());
            when(bookingRepository.findBlocking(eq(10L), any(), any(), isNull())).thenReturn(List.of(pending, prof));

            assertThatThrownBy(() -> service.create(req, professeur.getEmail()))
                    .isInstanceOf(BookingConflictException.class);
            assertThat(pending.getStatus()).isEqualTo(BookingStatus.EN_ATTENTE);
        }

        @Test
        @DisplayName("Vérification du créneau : disponible pour un professeur, pris pour un étudiant")
        void availability_dependsOnRole() {
            BookingRequest req = slotIn(48, 2);
            pendingStudentOn(req);

            assertThat(service.checkAvailability(10L, req.startTime(), req.endTime(), professeur.getEmail())
                    .available()).isTrue();
            assertThat(service.checkAvailability(10L, req.startTime(), req.endTime(), etudiant.getEmail())
                    .available()).isFalse();
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Création (D3, D5, D7, D10)")
    class Creation {

        @Test
        @DisplayName("D3 : un étudiant crée une demande EN_ATTENTE")
        void student_createsPendingRequest() {
            BookingResponse res = service.create(slotIn(48, 2), etudiant.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.EN_ATTENTE);
            assertThat(res.expiresAt()).isNotNull();
        }

        @Test
        @DisplayName("D3 : un professeur est confirmé directement")
        void professor_isConfirmedDirectly() {
            BookingResponse res = service.create(slotIn(48, 2), professeur.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.CONFIRMEE);
            assertThat(res.expiresAt()).isNull();
        }

        @Test
        @DisplayName("D3 : le personnel est confirmé directement")
        void staff_isConfirmedDirectly() {
            BookingResponse res = service.create(slotIn(48, 2), personnel.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("D7 : l'administrateur ne peut pas réserver")
        void admin_cannotBook() {
            assertThatThrownBy(() -> service.create(slotIn(48, 2), admin.getEmail()))
                    .isInstanceOf(AccessDeniedException.class);
            verify(bookingRepository, never()).save(any());
        }

        @Test
        @DisplayName("D5 : un étudiant doit demander au moins 4 h avant le début")
        void student_lessThan4hBefore_isRefused() {
            assertThatThrownBy(() -> service.create(slotIn(3, 1), etudiant.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("4 h");
        }

        @Test
        @DisplayName("D5 : le délai de 4 h ne s'applique pas au professeur")
        void professor_canBookSoon() {
            BookingResponse res = service.create(slotIn(1, 1), professeur.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("D10 : une salle en maintenance n'est pas réservable")
        void maintenanceRoom_isNotBookable() {
            room.setStatus(RoomStatus.EN_MAINTENANCE);
            assertThatThrownBy(() -> service.create(slotIn(48, 2), professeur.getEmail()))
                    .isInstanceOf(RoomNotAvailableException.class);
        }

        @Test
        @DisplayName("D10 : une salle désactivée est introuvable pour un étudiant")
        void disabledRoom_isNotFoundForStudent() {
            room.setStatus(RoomStatus.DESACTIVEE);
            assertThatThrownBy(() -> service.create(slotIn(48, 2), etudiant.getEmail()))
                    .isInstanceOf(RoomNotFoundException.class);
        }

        @Test
        @DisplayName("Chevauchement avec une réservation active → 409")
        void overlap_isRefused() {
            Booking taken = booking(personnel, BookingStatus.CONFIRMEE, LocalDateTime.now().plusHours(48));
            when(bookingRepository.findBlocking(eq(10L), any(), any(), isNull())).thenReturn(List.of(taken));
            assertThatThrownBy(() -> service.create(slotIn(48, 2), professeur.getEmail()))
                    .isInstanceOf(BookingConflictException.class);
        }

        @Test
        @DisplayName("Début après la fin → 400 (et non 500)")
        void startAfterEnd_isRefused() {
            LocalDateTime start = LocalDateTime.now().plusDays(2);
            BookingRequest req = new BookingRequest(10L, start, start.minusHours(1), null);
            assertThatThrownBy(() -> service.create(req, professeur.getEmail()))
                    .isInstanceOf(BookingRuleException.class);
        }

        @Test
        @DisplayName("D1 : créer une réservation ne modifie jamais le statut de la salle")
        void creation_neverTouchesRoomStatus() {
            service.create(slotIn(48, 2), professeur.getEmail());
            assertThat(room.getStatus()).isEqualTo(RoomStatus.DISPONIBLE);
            verify(roomRepository, never()).save(any());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Modification et annulation (D4)")
    class ModificationAndCancellation {

        @Test
        @DisplayName("D4 : une réservation confirmée ne se modifie pas")
        void confirmed_cannotBeModified() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(3));
            assertThatThrownBy(() -> service.update(b.getId(), slotIn(72, 1), professeur.getEmail()))
                    .isInstanceOf(BookingModificationNotAllowedException.class)
                    .hasMessageContaining("Annulez-la");
        }

        @Test
        @DisplayName("D4 : une demande en attente se modifie, avec les règles de création revérifiées")
        void pending_canBeModified() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(3));
            BookingResponse res = service.update(b.getId(), slotIn(96, 1), etudiant.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.EN_ATTENTE);
        }

        @Test
        @DisplayName("Modification : la salle ne peut pas être changée")
        void update_cannotChangeRoom() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(3));
            LocalDateTime s = LocalDateTime.now().plusDays(4);
            BookingRequest otherRoom = new BookingRequest(99L, s, s.plusHours(1), null);
            assertThatThrownBy(() -> service.update(b.getId(), otherRoom, etudiant.getEmail()))
                    .isInstanceOf(BookingRuleException.class);
        }

        @Test
        @DisplayName("D4 : une réservation confirmée s'annule avant le début")
        void confirmed_canBeCancelledBeforeStart() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(1));
            BookingResponse res = service.cancel(b.getId(), professeur.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.ANNULEE);
        }

        @Test
        @DisplayName("D4 : une réservation commencée ne s'annule pas")
        void started_cannotBeCancelled() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().minusMinutes(10));
            assertThatThrownBy(() -> service.cancel(b.getId(), professeur.getEmail()))
                    .isInstanceOf(BookingCancellationNotAllowedException.class);
        }

        @Test
        @DisplayName("Une demande refusée ne s'annule pas")
        void rejected_cannotBeCancelled() {
            Booking b = booking(etudiant, BookingStatus.REFUSEE, LocalDateTime.now().plusDays(1));
            assertThatThrownBy(() -> service.cancel(b.getId(), etudiant.getEmail()))
                    .isInstanceOf(BookingCancellationNotAllowedException.class);
        }

        @Test
        @DisplayName("On ne peut annuler que ses propres réservations")
        void cancel_otherUsersBooking_isForbidden() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(1));
            assertThatThrownBy(() -> service.cancel(b.getId(), etudiant.getEmail()))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("D1 : annuler ne modifie pas le statut de la salle")
        void cancel_neverTouchesRoomStatus() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(1));
            service.cancel(b.getId(), professeur.getEmail());
            verify(roomRepository, never()).save(any());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Validation par le Personnel (D3) et expiration (D5)")
    class ValidationAndExpiry {

        @Test
        @DisplayName("D3 : le personnel confirme une demande en attente")
        void approve_pending() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(3));
            BookingResponse res = service.approve(b.getId(), personnel.getEmail());
            assertThat(res.status()).isEqualTo(BookingStatus.CONFIRMEE);
            assertThat(b.getDecidedBy()).isEqualTo(personnel.getEmail());
            verify(notificationService).notify(eq(etudiant), eq(NotificationType.BOOKING_CONFIRMED), anyString(), anyString(), anyString());
        }

        @Test
        @DisplayName("D3 : le personnel refuse une demande avec un motif")
        void reject_pending() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(3));
            BookingResponse res = service.reject(b.getId(), personnel.getEmail(), "Salle réservée aux examens");
            assertThat(res.status()).isEqualTo(BookingStatus.REFUSEE);
            assertThat(res.decisionReason()).isEqualTo("Salle réservée aux examens");
        }

        @Test
        @DisplayName("D3 : une réservation déjà confirmée ne se valide pas une seconde fois")
        void approve_alreadyConfirmed_isRefused() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(3));
            assertThatThrownBy(() -> service.approve(b.getId(), personnel.getEmail()))
                    .isInstanceOf(BookingRuleException.class);
        }

        @Test
        @DisplayName("D5 : une demande expirée ne peut plus être validée")
        void approve_expired_isRefused() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(5));
            b.setCreatedAt(LocalDateTime.now().minusHours(25));
            assertThatThrownBy(() -> service.approve(b.getId(), personnel.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("expiré");
        }

        @Test
        @DisplayName("D5 : échéance = 24 h après la création si le créneau est loin")
        void deadline_isCreationPlus24h_whenSlotIsFar() {
            Booking b = new Booking();
            LocalDateTime created = LocalDateTime.of(2027, 1, 10, 9, 0);
            b.setCreatedAt(created);
            b.setStartTime(created.plusDays(10));
            assertThat(BookingRules.defaults().pendingDeadline(b)).isEqualTo(created.plusHours(24));
        }

        @Test
        @DisplayName("D5 : échéance = 2 h avant le début si le créneau est proche")
        void deadline_isStartMinus2h_whenSlotIsClose() {
            Booking b = new Booking();
            LocalDateTime created = LocalDateTime.of(2027, 1, 10, 9, 0);
            b.setCreatedAt(created);
            b.setStartTime(created.plusHours(6));
            assertThat(BookingRules.defaults().pendingDeadline(b)).isEqualTo(created.plusHours(4));
        }

        @Test
        @DisplayName("D5 : le planificateur expire les demandes échues et garde les autres")
        void scheduler_expiresOnlyOverdueRequests() {
            Booking overdue = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(5));
            overdue.setCreatedAt(LocalDateTime.now().minusHours(25));
            Booking tooClose = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusMinutes(90));
            Booking fresh = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(5));
            when(bookingRepository.findAllPending()).thenReturn(List.of(overdue, tooClose, fresh));

            service.expireOverdue();

            assertThat(overdue.getStatus()).isEqualTo(BookingStatus.EXPIREE);
            assertThat(tooClose.getStatus()).isEqualTo(BookingStatus.EXPIREE);
            assertThat(fresh.getStatus()).isEqualTo(BookingStatus.EN_ATTENTE);
            verify(roomRepository, never()).save(any()); // D1 : aucune salle modifiée
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Liste d'attente (D2)")
    class Waitlist {

        private WaitlistRequest waitSlot(long hoursFromNow) {
            LocalDateTime start = LocalDateTime.now().plusHours(hoursFromNow).withSecond(0).withNano(0);
            return new WaitlistRequest(10L, start, start.plusHours(2), null);
        }

        private WaitlistEntry entry(User u, LocalDateTime start, LocalDateTime createdAt) {
            WaitlistEntry w = new WaitlistEntry();
            w.setId(ids.incrementAndGet());
            w.setUser(u);
            w.setRoom(room);
            w.setStartTime(start);
            w.setEndTime(start.plusHours(2));
            w.setStatus(WaitlistStatus.ACTIVE);
            w.setCreatedAt(createdAt);
            return w;
        }

        @Test
        @DisplayName("D2 : on ne s'inscrit pas sur un créneau libre (il faut réserver)")
        void join_freeSlot_isRefused() {
            assertThatThrownBy(() -> service.joinWaitlist(waitSlot(48), etudiant.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("libre");
        }

        @Test
        @DisplayName("D2 : inscription sur un créneau pris")
        void join_takenSlot_isAccepted() {
            when(bookingRepository.existsConflict(eq(10L), any(), any(), isNull())).thenReturn(true);
            var res = service.joinWaitlist(waitSlot(48), etudiant.getEmail());
            assertThat(res.status()).isEqualTo(WaitlistStatus.ACTIVE);
        }

        @Test
        @DisplayName("D2 : pas de double inscription sur le même créneau")
        void join_twice_isRefused() {
            when(bookingRepository.existsConflict(eq(10L), any(), any(), isNull())).thenReturn(true);
            when(waitlistRepository.existsByUserIdAndRoomIdAndStartTimeAndEndTimeAndStatus(
                    eq(1L), eq(10L), any(), any(), eq(WaitlistStatus.ACTIVE))).thenReturn(true);
            assertThatThrownBy(() -> service.joinWaitlist(waitSlot(48), etudiant.getEmail()))
                    .isInstanceOf(WaitlistConflictException.class);
        }

        @Test
        @DisplayName("D2 : à l'annulation, le professeur passe avant l'étudiant inscrit plus tôt")
        void release_servesProfessorBeforeEarlierStudent() {
            LocalDateTime start = LocalDateTime.now().plusDays(2).withNano(0);
            Booking holder = booking(personnel, BookingStatus.CONFIRMEE, start);

            WaitlistEntry studentFirst = entry(etudiant, start, LocalDateTime.now().minusHours(5));
            WaitlistEntry profLater    = entry(professeur, start, LocalDateTime.now().minusHours(1));
            when(waitlistRepository.findActiveOverlapping(eq(10L), any(), any()))
                    .thenReturn(new ArrayList<>(List.of(studentFirst, profLater)));
            // libre pour le premier servi, pris ensuite
            when(bookingRepository.existsConflict(eq(10L), any(), any(), isNull()))
                    .thenReturn(false, true);

            service.cancel(holder.getId(), personnel.getEmail());

            assertThat(profLater.getStatus()).isEqualTo(WaitlistStatus.SERVIE);
            assertThat(studentFirst.getStatus()).isEqualTo(WaitlistStatus.ACTIVE);

            ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
            verify(bookingRepository, atLeast(2)).save(saved.capture());
            Booking created = saved.getAllValues().stream()
                    .filter(b -> b.getUser() == professeur).findFirst().orElseThrow();
            assertThat(created.getStatus()).isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("D2 + D3 : un étudiant servi reçoit une demande EN_ATTENTE")
        void release_studentGetsPendingRequest() {
            LocalDateTime start = LocalDateTime.now().plusDays(2).withNano(0);
            Booking holder = booking(personnel, BookingStatus.CONFIRMEE, start);
            WaitlistEntry student = entry(etudiant, start, LocalDateTime.now().minusHours(2));
            when(waitlistRepository.findActiveOverlapping(eq(10L), any(), any()))
                    .thenReturn(new ArrayList<>(List.of(student)));

            service.cancel(holder.getId(), personnel.getEmail());

            assertThat(student.getStatus()).isEqualTo(WaitlistStatus.SERVIE);
            ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
            verify(bookingRepository, atLeast(2)).save(saved.capture());
            assertThat(saved.getAllValues()).anyMatch(
                    b -> b.getUser() == etudiant && b.getStatus() == BookingStatus.EN_ATTENTE);
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Sprint 4 — Notifications (NOTIF) et libération des créneaux (ADMIN)")
    class Notifications {

        @Test
        @DisplayName("NOTIF : un refus notifie l'étudiant avec le motif")
        void reject_notifiesWithReason() {
            Booking b = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(3));
            service.reject(b.getId(), personnel.getEmail(), "Examen prévu");
            verify(notificationService).notify(eq(etudiant), eq(NotificationType.BOOKING_REJECTED),
                    anyString(), contains("Motif : Examen prévu"), eq("/mes-reservations"));
        }

        @Test
        @DisplayName("NOTIF : une demande expirée notifie l'étudiant")
        void expire_notifies() {
            Booking overdue = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(5));
            overdue.setCreatedAt(LocalDateTime.now().minusHours(25));
            when(bookingRepository.findAllPending()).thenReturn(List.of(overdue));
            service.expireOverdue();
            verify(notificationService).notify(eq(etudiant), eq(NotificationType.BOOKING_EXPIRED),
                    anyString(), anyString(), anyString());
        }

        @Test
        @DisplayName("NOTIF : l'inscrit servi par la liste d'attente est notifié")
        void waitlistServed_notifies() {
            LocalDateTime start = LocalDateTime.now().plusDays(2).withNano(0);
            Booking holder = booking(personnel, BookingStatus.CONFIRMEE, start);
            WaitlistEntry w = new WaitlistEntry();
            w.setId(ids.incrementAndGet());
            w.setUser(professeur);
            w.setRoom(room);
            w.setStartTime(start);
            w.setEndTime(start.plusHours(2));
            w.setStatus(WaitlistStatus.ACTIVE);
            w.setCreatedAt(LocalDateTime.now().minusHours(1));
            when(waitlistRepository.findActiveOverlapping(eq(10L), any(), any()))
                    .thenReturn(new ArrayList<>(List.of(w)));

            service.cancel(holder.getId(), personnel.getEmail());

            verify(notificationService).notify(eq(professeur), eq(NotificationType.WAITLIST_SERVED),
                    anyString(), contains("confirmée"), anyString());
        }

        @Test
        @DisplayName("NOTIF : une annulation due à la maintenance notifie le propriétaire")
        void maintenanceCancellation_notifies() {
            Booking b = booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().plusDays(2));
            service.cancelForRoomUnavailability(room, List.of(b), RoomStatus.EN_MAINTENANCE, personnel.getEmail());
            assertThat(b.getStatus()).isEqualTo(BookingStatus.ANNULEE);
            verify(notificationService).notify(eq(professeur), eq(NotificationType.BOOKING_CANCELLED),
                    anyString(), contains("maintenance"), anyString());
        }

        @Test
        @DisplayName("RM-ADM-05 : un compte désactivé libère ses réservations futures et ses listes d'attente")
        void releaseUserBookings_cancelsAndClosesWaitlist() {
            Booking future = booking(etudiant, BookingStatus.EN_ATTENTE, LocalDateTime.now().plusDays(2));
            WaitlistEntry w = new WaitlistEntry();
            w.setId(ids.incrementAndGet());
            w.setUser(etudiant);
            w.setRoom(room);
            w.setStatus(WaitlistStatus.ACTIVE);
            when(bookingRepository.findFutureActiveByUser(eq(1L), any())).thenReturn(List.of(future));
            when(waitlistRepository.findActiveByUser(1L)).thenReturn(List.of(w));

            int n = service.releaseUserBookings(etudiant, "compte désactivé", "root@admin.univ.fr", false);

            assertThat(n).isEqualTo(1);
            assertThat(future.getStatus()).isEqualTo(BookingStatus.ANNULEE);
            assertThat(w.getStatus()).isEqualTo(WaitlistStatus.ANNULEE);
            verify(notificationService, never()).notify(eq(etudiant), any(), anyString(), anyString(), anyString());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("Sprint 5 — Quotas réglables (RM-PARAM)")
    class Quotas {

        @Test
        @DisplayName("Un étudiant avec 3 demandes en attente ne peut pas en faire une 4e")
        void student_maxPending() {
            when(bookingRepository.countFutureByUserAndStatus(eq(1L), eq(BookingStatus.EN_ATTENTE), any()))
                    .thenReturn(3L);
            assertThatThrownBy(() -> service.create(slotIn(48, 2), etudiant.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("3 demande(s) en attente");
            verify(bookingRepository, never()).save(any());
        }

        @Test
        @DisplayName("Limite de réservations à venir pour un professeur")
        void professor_maxActive() {
            when(bookingRepository.countFutureActiveByUser(eq(2L), any())).thenReturn(10L);
            assertThatThrownBy(() -> service.create(slotIn(48, 2), professeur.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("10 réservations");
        }

        @Test
        @DisplayName("Durée maximale (8 h par défaut) pour un étudiant ou un professeur, pas pour le Personnel")
        void maxDuration() {
            assertThatThrownBy(() -> service.create(slotIn(48, 9), professeur.getEmail()))
                    .isInstanceOf(BookingRuleException.class)
                    .hasMessageContaining("8 h");
            assertThat(service.create(slotIn(48, 9), personnel.getEmail()).status())
                    .isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("Le Personnel n'est pas limité par les quotas")
        void personnel_exempt() {
            when(bookingRepository.countFutureActiveByUser(eq(3L), any())).thenReturn(500L);
            assertThat(service.create(slotIn(48, 2), personnel.getEmail()).status())
                    .isEqualTo(BookingStatus.CONFIRMEE);
        }

        @Test
        @DisplayName("Les valeurs réglées sont lues à chaque demande")
        void customRules() {
            BookingService strict = new BookingService(bookingRepository, roomRepository, userRepository,
                    waitlistRepository, auditService, notificationService, new BookingRules(24, 2, 4, 1, 10, 2));
            when(bookingRepository.countFutureByUserAndStatus(eq(1L), eq(BookingStatus.EN_ATTENTE), any()))
                    .thenReturn(1L);
            assertThatThrownBy(() -> strict.create(slotIn(48, 2), etudiant.getEmail()))
                    .isInstanceOf(BookingRuleException.class);
            assertThatThrownBy(() -> strict.create(slotIn(48, 3), professeur.getEmail()))
                    .hasMessageContaining("2 h");
        }
    }
}
