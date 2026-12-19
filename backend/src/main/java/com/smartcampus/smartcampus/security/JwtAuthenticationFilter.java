package com.smartcampus.smartcampus.security;

import com.smartcampus.smartcampus.service.JwtService;
import com.smartcampus.smartcampus.service.SessionGuardService;

import io.jsonwebtoken.Claims;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter
        extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final SessionGuardService sessionGuard;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            SessionGuardService sessionGuard
    ) {

        this.jwtService = jwtService;
        this.sessionGuard = sessionGuard;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorizationHeader =
                request.getHeader("Authorization");

        if (authorizationHeader == null
                || !authorizationHeader.startsWith("Bearer ")) {

            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(7);

        try {

            if (jwtService.isTokenValid(token)
                    && SecurityContextHolder
                    .getContext()
                    .getAuthentication() == null) {

                Claims claims =
                        jwtService.extractClaims(token);

                String email = claims.getSubject();

                // Sprint 4 — RM-AUTH-13 / RM-ADM-04 : compte désactivé ou sessions coupées
                // (changement de rôle) → le token n'authentifie plus.
                // Réponse 401 explicite : le frontend renvoie alors vers la page de connexion.
                if (!sessionGuard.isSessionAllowed(email, claims.getIssuedAt())) {
                    if (request.getRequestURI().startsWith("/api/auth/")) {
                        // Routes publiques (login, logout…) : on ignore simplement le vieux token
                        filterChain.doFilter(request, response);
                        return;
                    }
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                            "{\"message\":\"Votre session a été fermée. Veuillez vous reconnecter.\"}");
                    return;
                }

                String role = claims.get("role", String.class);

                var authorities = List.of(
                        new SimpleGrantedAuthority(
                                "ROLE_" + role
                        )
                );

                var authentication =
                        new UsernamePasswordAuthenticationToken(
                                email,
                                null,
                                authorities
                        );

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request)
                );

                SecurityContextHolder
                        .getContext()
                        .setAuthentication(authentication);
            }

        } catch (Exception exception) {

            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}