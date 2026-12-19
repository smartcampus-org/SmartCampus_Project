package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.entity.EmailVerificationToken;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.InvalidOrExpiredTokenException;
import com.smartcampus.smartcampus.repository.EmailVerificationTokenRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Sprint 5 — D6 / RM-AUTH-16 — Confirmation de l'adresse d'un compte Administrateur.
 * <ul>
 *   <li>Une inscription qui donne le rôle ADMIN crée le compte « en attente de confirmation » :
 *       la connexion est refusée (403, après un mot de passe correct) tant que l'adresse n'est pas confirmée.</li>
 *   <li>Le lien envoyé est unique, valable {@value #VALIDITY_HOURS} heures et à usage unique ;
 *       seule son empreinte SHA-256 est stockée.</li>
 *   <li>Un nouveau lien peut être demandé ; il annule les précédents. La réponse est toujours
 *       la même, que l'adresse existe ou non (RM-AUTH-08).</li>
 *   <li>Envoi, confirmation et échec sont journalisés.</li>
 * </ul>
 */
@Service
public class EmailVerificationService {

    public static final long VALIDITY_HOURS = 24;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository                   userRepository;
    private final EmailService                     emailService;
    private final AuditService                     auditService;

    public EmailVerificationService(EmailVerificationTokenRepository tokenRepository,
                                    UserRepository userRepository,
                                    EmailService emailService,
                                    @Lazy AuditService auditService) {
        this.tokenRepository = tokenRepository;
        this.userRepository  = userRepository;
        this.emailService    = emailService;
        this.auditService    = auditService;
    }

    /** Marque le compte en attente et envoie un nouveau lien (les anciens sont annulés). */
    @Transactional
    public void startVerification(User user) {
        user.setEmailVerificationPending(true);
        userRepository.save(user);

        LocalDateTime now = LocalDateTime.now();
        tokenRepository.invalidateForUser(user.getId(), now);

        String raw = newToken();
        EmailVerificationToken t = new EmailVerificationToken();
        t.setUser(user);
        t.setTokenHash(hash(raw));
        t.setCreatedAt(now);
        t.setExpiresAt(now.plusHours(VALIDITY_HOURS));
        tokenRepository.save(t);

        emailService.sendAdminVerificationEmail(user.getEmail(), user.getFirstName(), raw, VALIDITY_HOURS);
        auditService.log(AuditLog.EMAIL_VERIFICATION_SENT, user.getEmail(),
                "Lien de confirmation d'adresse Admin envoyé (" + VALIDITY_HOURS + " h)", AuditLog.SUCCESS);
    }

    /** Confirme l'adresse ; lien inconnu, expiré ou déjà utilisé → 400. */
    @Transactional
    public void verify(String rawToken) {
        LocalDateTime now = LocalDateTime.now();
        EmailVerificationToken t = rawToken == null || rawToken.isBlank() ? null
                : tokenRepository.findByTokenHash(hash(rawToken.trim())).orElse(null);
        if (t == null || t.getUsedAt() != null || !t.getExpiresAt().isAfter(now)) {
            auditService.log(AuditLog.EMAIL_VERIFIED, t != null ? t.getUser().getEmail() : "anonymous",
                    "Lien de confirmation invalide, expiré ou déjà utilisé", AuditLog.FAILURE);
            throw new InvalidOrExpiredTokenException("Le lien de confirmation est invalide ou a expiré.");
        }
        t.setUsedAt(now);
        tokenRepository.save(t);

        User user = t.getUser();
        user.setEmailVerificationPending(false);
        userRepository.save(user);
        auditService.log(AuditLog.EMAIL_VERIFIED, user.getEmail(), "Adresse Admin confirmée",
                AuditLog.SUCCESS, "emailVerificationPending=true", "emailVerificationPending=false");
    }

    /** Renvoie un lien si le compte attend une confirmation ; ne révèle rien sinon. */
    @Transactional
    public void resend(String email) {
        if (email == null) return;
        userRepository.findByEmail(email.trim())
                .filter(User::isEmailVerificationPending)
                .ifPresent(this::startVerification);
    }

    static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
