package com.smartcampus.smartcampus.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    /**
     * Sprint 5 — RM-SEC-07 — HTTPS obligatoire en production ({@code APP_REQUIRE_HTTPS=true}, profil prod) :
     * toute requête HTTP est redirigée vers HTTPS et l'en-tête HSTS est envoyé (1 an).
     * Derrière un proxy (Nginx, Traefik), {@code server.forward-headers-strategy=native} fait
     * reconnaître X-Forwarded-Proto.
     */
    private final boolean requireHttps;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          @Value("${app.security.require-https:false}") boolean requireHttps) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.requireHttps = requireHttps;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        if (requireHttps) {
            http.redirectToHttps(Customizer.withDefaults())
                .headers(h -> h.httpStrictTransportSecurity(hsts -> hsts
                        .includeSubDomains(true)
                        .maxAgeInSeconds(31_536_000)));
        }

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            .authorizeHttpRequests(auth -> auth

                // ── RM-AUTH-07 : la déconnexion exige un JWT (sans token → 403) ──
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()

                // ── Routes publiques ──────────────────────────────────────────
                .requestMatchers(
                        "/api/auth/login",
                        // RM-AUTH-03 — pas d'inscription publique : /api/auth/register n'existe plus
                        // (requête anonyme → 403) ; seul l'Admin crée les comptes (/api/admin/users)
                        "/api/auth/forgot-password",
                        "/api/auth/reset-password",
                        // Sprint 5 — D6 : vérification de l'adresse d'un compte Admin
                        "/api/auth/verify-email",
                        "/api/auth/resend-verification",
                        "/api/auth/email-domains",
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/api-docs/**",
                        "/v3/api-docs/**"
                ).permitAll()

                // ── Accès par rôle — routes legacy ────────────────────────────
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/personnel/**").hasRole("PERSONNEL")

                // ── D7 — Catalogue : seul le PERSONNEL modifie ─────────────────
                // L'Administrateur supervise le système mais ne gère ni les salles,
                // ni les bâtiments, ni les équipements. La lecture (GET) reste
                // ouverte à tout utilisateur authentifié.

                // Équipements — mutations
                .requestMatchers(HttpMethod.POST,   "/api/rooms/*/equipments")      .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PUT,    "/api/rooms/*/equipments/**")   .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.DELETE, "/api/rooms/*/equipments/**")   .hasRole("PERSONNEL")

                // Salles — mutations
                .requestMatchers(HttpMethod.POST,   "/api/rooms")                   .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PUT,    "/api/rooms/**")                .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PATCH,  "/api/rooms/**")                .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.DELETE, "/api/rooms/**")                .hasRole("PERSONNEL")

                // Bâtiments — mutations
                .requestMatchers(HttpMethod.POST,   "/api/buildings")               .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PUT,    "/api/buildings/**")            .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.DELETE, "/api/buildings/**")            .hasRole("PERSONNEL")

                // Lecture — tous les utilisateurs authentifiés
                .requestMatchers(HttpMethod.GET, "/api/rooms/**", "/api/rooms",
                                                 "/api/buildings/**", "/api/buildings")
                                                 .authenticated()

                // ── D3 — Validation des demandes : PERSONNEL uniquement ──────
                .requestMatchers(HttpMethod.POST,  "/api/bookings/bulk-decision")   .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.GET,   "/api/bookings/pending")         .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PATCH, "/api/bookings/*/approve")       .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PATCH, "/api/bookings/*/reject")        .hasRole("PERSONNEL")

                // ── D7 — Réservations : Étudiant, Professeur, Personnel (pas l'Admin)
                .requestMatchers("/api/bookings/**", "/api/bookings")
                        .hasAnyRole("ETUDIANT", "PROFESSEUR", "PERSONNEL")

                // ── Sprint 4 — SIGNAL (RM-REP-01) ─────────────────────────────
                .requestMatchers(HttpMethod.POST,  "/api/reports")                 .hasAnyRole("ETUDIANT", "PROFESSEUR")
                .requestMatchers(HttpMethod.GET,   "/api/reports/my")              .hasAnyRole("ETUDIANT", "PROFESSEUR")
                .requestMatchers(HttpMethod.GET,   "/api/reports")                 .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.PATCH, "/api/reports/*/status")        .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.POST,  "/api/reports/*/maintenance")   .hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.POST,  "/api/reports/*/equipment-out-of-order").hasRole("PERSONNEL")
                .requestMatchers(HttpMethod.GET,   "/api/reports/*")
                        .hasAnyRole("ETUDIANT", "PROFESSEUR", "PERSONNEL")
                .requestMatchers("/api/reports/**").denyAll()

                // ── Sprint 4 — NOTIF : chaque utilisateur connecté, ses propres notifications
                .requestMatchers("/api/notifications/**", "/api/notifications").authenticated()

                // Toute autre route nécessite une authentification
                .anyRequest().authenticated()
            )

            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
