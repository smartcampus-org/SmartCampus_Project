package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Décision D2 — Inscription sur la liste d'attente d'un créneau (salle + début + fin).
 * <p>
 * Quand le créneau se libère (annulation, refus, expiration), il est attribué d'abord aux
 * Professeurs et au Personnel inscrits, puis aux Étudiants, chacun dans l'ordre d'inscription.
 */
@Entity
@Table(
    name = "waitlist_entries",
    indexes = {
        @Index(name = "idx_waitlist_room",   columnList = "room_id"),
        @Index(name = "idx_waitlist_user",   columnList = "user_id"),
        @Index(name = "idx_waitlist_status", columnList = "status")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class WaitlistEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Column(length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WaitlistStatus status = WaitlistStatus.ACTIVE;

    /** Réservation créée quand l'inscription a été servie. */
    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
