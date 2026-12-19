package com.smartcampus.smartcampus.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * SC-95 — Service d'envoi d'e-mails
 * Utilise JavaMailSender (SMTP réel ou simulé selon la configuration).
 * En mode développement, les e-mails sont simplement loggés si aucun SMTP n'est configuré.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@smartcampus.ma}")
    private String fromAddress;

    @Value("${app.email.enabled:false}")
    private boolean emailEnabled;

    /** Sprint 4 — URL du frontend utilisée dans les liens des emails. */
    @Value("${app.frontend.url:http://localhost:3000}")
    private String frontendUrl = "http://localhost:3000";

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /**
     * Envoie le lien de réinitialisation de mot de passe.
     * SC-88 — Réinitialiser mot de passe oublié
     */
    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        String subject = "[SmartCampus] Réinitialisation de votre mot de passe";
        String resetLink = frontendUrl + "/reset-password?token=" + resetToken;
        String body = String.format(
                "Bonjour,\n\n" +
                "Vous avez demandé la réinitialisation de votre mot de passe SmartCampus.\n\n" +
                "Cliquez sur le lien suivant (valable 30 minutes, usage unique) :\n%s\n\n" +
                "Si vous n'êtes pas à l'origine de cette demande, ignorez cet e-mail.\n\n" +
                "L'équipe SmartCampus",
                resetLink
        );

        sendEmail(toEmail, subject, body);
    }

    /**
     * Envoie un e-mail de confirmation d'inscription.
     * SC-86 — Créer un compte avec e-mail institutionnel
     */
    public void sendWelcomeEmail(String toEmail, String firstName) {
        String subject = "[SmartCampus] Bienvenue sur la plateforme !";
        String body = String.format(
                "Bonjour %s,\n\n" +
                "Votre compte SmartCampus a été créé avec succès.\n" +
                "Vous pouvez maintenant vous connecter avec votre adresse : %s\n\n" +
                "L'équipe SmartCampus",
                firstName, toEmail
        );

        sendEmail(toEmail, subject, body);
    }

    /**
     * RM-AUTH-03 — Lien d'activation d'un compte créé par l'Administrateur.
     * L'utilisateur choisit lui-même son mot de passe (l'Admin ne le connaît jamais, RM-ADM-02).
     */
    public void sendAccountInvitationEmail(String toEmail, String firstName, String role,
                                           String token, long validityHours) {
        String link = frontendUrl + "/reset-password?token=" + token + "&invitation=1";
        String body = String.format(
                "Bonjour %s,\n\n" +
                "L'administration de SmartCampus vous a créé un compte (rôle : %s).\n" +
                "Identifiant : %s\n\n" +
                "Pour activer votre compte, choisissez votre mot de passe avec le lien suivant " +
                "(valable %d heures, usage unique) :\n%s\n\n" +
                "Passé ce délai, utilisez « Mot de passe oublié ? » sur la page de connexion.\n\n" +
                "L'équipe SmartCampus",
                firstName, role, toEmail, validityHours, link
        );
        sendEmail(toEmail, "[SmartCampus] Activez votre compte", body);
    }

    /**
     * Sprint 5 — D6 / RM-AUTH-16 — Lien de confirmation de l'adresse d'un compte Admin.
     */
    public void sendAdminVerificationEmail(String toEmail, String firstName, String token, long validityHours) {
        String link = frontendUrl + "/verify-email?token=" + token;
        String body = String.format(
                "Bonjour %s,\n\n" +
                "Un compte Administrateur SmartCampus a été créé avec cette adresse.\n" +
                "Pour l'activer, confirmez votre adresse avec le lien suivant (valable %d heures, usage unique) :\n%s\n\n" +
                "Si vous n'êtes pas à l'origine de cette inscription, ignorez cet e-mail : le compte restera inactif.\n\n" +
                "L'équipe SmartCampus",
                firstName, validityHours, link
        );
        sendEmail(toEmail, "[SmartCampus] Confirmez votre adresse Administrateur", body);
    }

    /**
     * Notification générique (réservations, liste d'attente — décisions D2, D3, D5).
     */
    public void sendNotification(String toEmail, String subject, String body) {
        sendEmail(toEmail, "[SmartCampus] " + subject, body);
    }

    /**
     * Méthode interne d'envoi.
     * Si emailEnabled=false, l'e-mail est simplement loggé (mode test/simulation).
     */
    private void sendEmail(String to, String subject, String body) {
        if (!emailEnabled) {
            // Mode simulation : log l'e-mail sans l'envoyer
            log.info("=== [EMAIL SIMULÉ] ===");
            log.info("De      : {}", fromAddress);
            log.info("À       : {}", to);
            log.info("Sujet   : {}", subject);
            log.info("Contenu :\n{}", body);
            log.info("=====================");
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("E-mail envoyé à {}", to);
        } catch (Exception e) {
            log.error("Échec de l'envoi d'e-mail à {} : {}", to, e.getMessage());
            // On ne propage pas l'exception pour ne pas bloquer le flux principal
        }
    }
}
