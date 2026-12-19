package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * Sprint 4 — RM-AUTH-13 / RM-ADM-04 — Coupe les sessions d'un utilisateur.
 * <p>
 * Un JWT est sans état : pour couper toutes les sessions d'un compte (changement de rôle,
 * désactivation), on enregistre {@code users.sessions_invalidated_at}. Tout token émis
 * avant cette date est refusé, comme celui d'un compte désactivé ou supprimé.
 * Contrairement à la blacklist en mémoire (RM-AUTH-07), cette coupure survit au redémarrage.
 */
@Service
public class SessionGuardService {

    private final UserRepository userRepository;

    public SessionGuardService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public boolean isSessionAllowed(String email, Date issuedAt) {
        if (email == null) return false;
        return userRepository.findByEmail(email).map(user -> {
            if (!user.isEnabled()) return false;
            LocalDateTime cut = user.getSessionsInvalidatedAt();
            if (cut == null) return true;
            if (issuedAt == null) return false;
            // iat est à la seconde près : comparaison à la seconde
            LocalDateTime iat = LocalDateTime.ofInstant(issuedAt.toInstant(), ZoneId.systemDefault())
                    .truncatedTo(ChronoUnit.SECONDS);
            return !iat.isBefore(cut.truncatedTo(ChronoUnit.SECONDS));
        }).orElse(false);
    }
}
