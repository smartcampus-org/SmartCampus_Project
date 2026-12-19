package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Sprint 4 — RM-ADM-03 — Nombre de comptes actifs ayant ce rôle (jamais zéro Admin actif). */
    @Query("SELECT COUNT(u) FROM User u WHERE u.role.name = :role AND u.enabled = true")
    long countEnabledByRole(@Param("role") String role);

    /** Sprint 5 — RM-STAT-01 — Par rôle : [nom du rôle, total, actifs]. */
    @Query("""
        SELECT r.name, COUNT(u), SUM(CASE WHEN u.enabled = true THEN 1 ELSE 0 END)
        FROM User u JOIN u.role r
        GROUP BY r.name
        """)
    java.util.List<Object[]> countByRoleGrouped();

    /** Sprint 5 — Tableau de bord Admin : comptes verrouillés en ce moment. */
    @Query("SELECT COUNT(u) FROM User u WHERE u.locked = true AND (u.lockedUntil IS NULL OR u.lockedUntil > :now)")
    long countLocked(@Param("now") java.time.LocalDateTime now);

    long countByEnabledFalse();

    long countByEmailVerificationPendingTrue();
}
