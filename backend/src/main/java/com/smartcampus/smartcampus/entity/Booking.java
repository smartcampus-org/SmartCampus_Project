package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SC-124 — Réservation d'une salle par un utilisateur.
 * <p>
 * Une réservation lie un {@link User} à une {@link Room} pour une plage horaire donnée.
 * Son statut évolue via {@link BookingStatus} (EN_ATTENTE → CONFIRMEE ou ANNULEE).
 */
@Entity
@Table(
    name = "bookings",
    indexes = {
        @Index(name = "idx_bookings_user",   columnList = "user_id"),
        @Index(name = "idx_bookings_room",   columnList = "room_id"),
        @Index(name = "idx_bookings_status", columnList = "status"),
        @Index(name = "idx_bookings_start",  columnList = "start_time")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Utilisateur ayant effectué la réservation. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Salle réservée. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    /** Date et heure de début de la réservation. */
    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    /** Date et heure de fin de la réservation. */
    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    /** Statut courant de la réservation. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.EN_ATTENTE;

    /** Motif ou objet de la réservation (facultatif). */
    @Column(length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
