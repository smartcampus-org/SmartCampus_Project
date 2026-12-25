package com.smartcampus.smartcampus.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * RM-SEC-05 — Adresse IP du client, y compris dans les tâches {@code @Async}.
 * <p>
 * Le journal d'audit est écrit dans un autre thread, où la requête HTTP n'est plus accessible.
 * {@link AsyncConfig} relève donc l'adresse dans le thread de la requête et la transmet ici.
 */
public final class ClientIpContext {

    public static final String UNKNOWN = "unknown";

    private static final ThreadLocal<String> TRANSMITTED = new ThreadLocal<>();

    private ClientIpContext() {}

    /** Adresse transmise à la tâche asynchrone, sinon celle de la requête en cours, sinon « unknown ». */
    public static String current() {
        String transmitted = TRANSMITTED.get();
        if (transmitted != null) return transmitted;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return resolve(attrs.getRequest());
        }
        return UNKNOWN;
    }

    /** Exécute la tâche avec l'adresse donnée, puis nettoie le thread (il est réutilisé). */
    static void runWith(String ip, Runnable task) {
        TRANSMITTED.set(ip);
        try {
            task.run();
        } finally {
            TRANSMITTED.remove();
        }
    }

    /** Tient compte des proxys : X-Forwarded-For, puis X-Real-IP (Nginx du frontend), puis la connexion. */
    private static String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) return realIp.trim();
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : UNKNOWN;
    }
}
