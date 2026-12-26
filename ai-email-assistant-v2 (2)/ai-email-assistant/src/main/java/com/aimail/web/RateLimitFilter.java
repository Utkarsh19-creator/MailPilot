package com.aimail.web;

import com.aimail.infra.RateLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Protects the expensive endpoints (LLM calls, Gmail sync) per signed-in account. */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final Pattern EXPENSIVE =
            Pattern.compile("^/api/(sync|ask|eval/run|emails/\\d+/(draft/regenerate|explain|actions)|subscriptions/\\d+/cancel-draft)$");

    private final RateLimiter limiter;

    public RateLimitFilter(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(req.getMethod())) {
            Matcher m = EXPENSIVE.matcher(req.getRequestURI());
            HttpSession s = req.getSession(false);
            if (m.matches() && s != null && s.getAttribute("accountId") instanceof Long accountId) {
                String g = m.group(1);
                String bucket = g.startsWith("emails") || g.startsWith("subscriptions") ? "ai" : g;
                int limit = switch (bucket) {
                    case "sync" -> 6;
                    case "eval/run" -> 2;
                    default -> 30;
                };
                if (!limiter.allow(bucket, accountId, limit, Duration.ofMinutes(1))) {
                    res.setHeader("Retry-After", "60");
                    res.sendError(429, "Too many requests - slow down and try again in a minute.");
                    return;
                }
            }
        }
        chain.doFilter(req, res);
    }
}
