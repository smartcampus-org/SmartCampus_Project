package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.PasswordPolicy;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Sprint 5 — D6 / RM-AUTH-16 — Compte Administrateur principal créé au démarrage.
 * <ul>
 *   <li>Adresse et mot de passe lus dans {@code APP_ADMIN_EMAIL} / {@code APP_ADMIN_PASSWORD}
 *       (jamais dans le code). Sans adresse, rien n'est créé.</li>
 *   <li>Le mot de passe doit respecter RM-AUTH-04, sinon l'application refuse de démarrer.</li>
 *   <li>Le compte est créé seulement s'il n'existe pas : un redémarrage ne change ni son mot de passe
 *       ni son rôle. Son adresse est considérée comme confirmée (elle vient de l'exploitant).</li>
 *   <li>S'il n'y a aucun Administrateur actif et aucune adresse configurée, un avertissement est écrit.</li>
 * </ul>
 */
@Service
public class MainAdminService {

    private static final Logger log = LoggerFactory.getLogger(MainAdminService.class);

    private final UserRepository  userRepository;
    private final RoleRepository  roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService    auditService;

    private final String email;
    private final String password;
    private final String firstName;
    private final String lastName;

    public MainAdminService(UserRepository userRepository, RoleRepository roleRepository,
                            PasswordEncoder passwordEncoder, @Lazy AuditService auditService,
                            @Value("${app.admin.email:}") String email,
                            @Value("${app.admin.password:}") String password,
                            @Value("${app.admin.first-name:Administrateur}") String firstName,
                            @Value("${app.admin.last-name:Principal}") String lastName) {
        this.userRepository  = userRepository;
        this.roleRepository  = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService    = auditService;
        this.email     = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        this.password  = password == null ? "" : password;
        this.firstName = firstName;
        this.lastName  = lastName;
    }

    /** @return vrai si le compte a été créé à cet appel. */
    @Transactional
    public boolean ensureMainAdmin() {
        if (email.isEmpty()) {
            if (userRepository.countEnabledByRole("ADMIN") == 0) {
                log.warn("Aucun Administrateur actif. Définissez APP_ADMIN_EMAIL et APP_ADMIN_PASSWORD "
                        + "pour créer le compte Administrateur principal au démarrage (D6).");
            }
            return false;
        }
        if (userRepository.findByEmail(email).isPresent()) {
            log.info("Compte Administrateur principal déjà présent : {}", AuditService.maskEmail(email));
            return false;
        }
        if (!password.matches(PasswordPolicy.REGEX)) {
            throw new IllegalStateException("APP_ADMIN_PASSWORD ne respecte pas la politique de mot de passe "
                    + "(8 à 72 caractères, au moins une majuscule, une minuscule et un chiffre).");
        }

        Role admin = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("Le rôle ADMIN n'existe pas"));
        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(admin);
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        user.setEmailVerificationPending(false);
        userRepository.save(user);

        auditService.log(AuditLog.MAIN_ADMIN_CREATED, email,
                "Compte Administrateur principal créé au démarrage (D6)", AuditLog.SUCCESS);
        log.info("Compte Administrateur principal créé : {}", AuditService.maskEmail(email));
        return true;
    }
}
