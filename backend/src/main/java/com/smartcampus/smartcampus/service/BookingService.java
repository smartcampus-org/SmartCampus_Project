package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.BookingResponse;
import com.smartcampus.smartcampus.entity.Booking;
import com.smartcampus.smartcampus.entity.BookingStatus;
import com.smartcampus.smartcampus.repository.BookingRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * SC-124 — Logique métier des réservations de salles.
 * <p>
 * Toutes les lectures sont filtrées par l'email de l'utilisateur connecté :
 * un utilisateur ne peut jamais voir les réservations des autres.
 */
@Service
@Transactional(readOnly = true)
public class BookingService {

    private final BookingRepository bookingRepository;

    public BookingService(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    // =========================================================================
    // SC-124 — Consultation "Mes réservations"
    // =========================================================================

    /**
     * Retourne toutes les réservations (passées et futures) de l'utilisateur connecté.
     *
     * @param email    email extrait du principal JWT
     * @param pageable pagination et tri
     * @return page de réservations (toutes, sans filtre de statut)
     */
    public Page<BookingResponse> findMyBookings(String email, Pageable pageable) {
        return bookingRepository
                .findByUserEmail(email, pageable)
                .map(this::toResponse);
    }

    /**
     * Retourne les réservations de l'utilisateur connecté filtrées par statut.
     *
     * @param email    email extrait du principal JWT
     * @param status   statut cible (EN_ATTENTE, CONFIRMEE, ANNULEE)
     * @param pageable pagination et tri
     * @return page de réservations filtrées
     */
    public Page<BookingResponse> findMyBookingsByStatus(
            String email, BookingStatus status, Pageable pageable) {

        return bookingRepository
                .findByUserEmailAndStatus(email, status, pageable)
                .map(this::toResponse);
    }

    // =========================================================================
    // Mapping interne
    // =========================================================================

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(
                b.getId(),
                b.getRoom().getName() != null ? b.getRoom().getName() : b.getRoom().getRoomNumber(),
                b.getRoom().getRoomNumber(),
                b.getRoom().getBuilding().getName(),
                b.getStartTime(),
                b.getEndTime(),
                b.getStatus(),
                b.getReason(),
                b.getCreatedAt()
        );
    }
}
