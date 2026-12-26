package com.aimail.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * CSRF defence for a cookie-session API: every state-changing call must carry a custom header that a
 * cross-site form or image cannot set. The bundled UI always sends it.
 */
@Component
public class CsrfHeaderFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        boolean guarded = path.startsWith("/api/") || path.equals("/auth/logout");
        if (guarded && !SAFE.contains(req.getMethod()) && !"aimail".equals(req.getHeader("X-Requested-With"))) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "Missing X-Requested-With header");
            return;
        }
        chain.doFilter(req, res);
    }
}
