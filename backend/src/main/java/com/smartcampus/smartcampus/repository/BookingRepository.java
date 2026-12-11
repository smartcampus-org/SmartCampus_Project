package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.Booking;
import com.smartcampus.smartcampus.entity.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * SC-124 — Accès aux données des réservations.
 */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Retourne toutes les réservations d'un utilisateur (par email), triées par date de début décroissante.
     * JOIN FETCH room et building pour éviter les requêtes N+1.
     * countQuery séparée obligatoire car Spring Data ne peut pas dériver le COUNT d'une requête avec JOIN FETCH.
     */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.user.email = :email
            ORDER BY b.startTime DESC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            WHERE b.user.email = :email
            """
    )
    Page<Booking> findByUserEmail(@Param("email") String email, Pageable pageable);

    /**
     * Retourne les réservations d'un utilisateur filtrées par statut.
     * countQuery séparée obligatoire (même raison que ci-dessus).
     */
    @Query(
        value = """
            SELECT b FROM Booking b
            JOIN FETCH b.room r
            JOIN FETCH r.building
            WHERE b.user.email = :email
              AND b.status = :status
            ORDER BY b.startTime DESC
            """,
        countQuery = """
            SELECT COUNT(b) FROM Booking b
            WHERE b.user.email = :email
              AND b.status = :status
            """
    )
    Page<Booking> findByUserEmailAndStatus(
            @Param("email") String email,
            @Param("status") BookingStatus status,
            Pageable pageable);
}
