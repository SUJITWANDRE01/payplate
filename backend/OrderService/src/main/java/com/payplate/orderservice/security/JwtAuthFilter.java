package com.payplate.orderservice.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Set<String> KITCHEN_OR_STAFF = Set.of("Admin", "Cook", "Waiter");
    private static final Set<String> USER_OR_ADMIN = Set.of("User", "Admin");

    private final SecretKey signingKey;

    public JwtAuthFilter(@Value("${jwt.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Missing authorization token");
            return;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(header.substring(7))
                    .getPayload();
            if (!"AUTH".equals(claims.get("type", String.class))) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid token type");
                return;
            }

            String role = claims.get("role", String.class);
            Number tokenUserId = claims.get("userid", Number.class);
            String path = request.getRequestURI();

            request.setAttribute("authRole", role);
            if (tokenUserId != null) {
                request.setAttribute("authUserId", tokenUserId.intValue());
            }

            if ((path.equals("/orders/kitchen") || path.equals("/orders/updateStatus"))
                    && !KITCHEN_OR_STAFF.contains(role)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Staff role required");
                return;
            }

            if (path.startsWith("/orders/user/")) {
                if (!USER_OR_ADMIN.contains(role)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Forbidden");
                    return;
                }
                if (!"Admin".equals(role) && tokenUserId != null) {
                    String requestedId = path.substring("/orders/user/".length());
                    if (!String.valueOf(tokenUserId.intValue()).equals(requestedId)) {
                        response.sendError(HttpServletResponse.SC_FORBIDDEN, "Cannot access another user's orders");
                        return;
                    }
                }
            }

            if ((path.equals("/orders/confirm") || path.equals("/orders/update"))
                    && !USER_OR_ADMIN.contains(role)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Customer role required");
                return;
            }
        } catch (JwtException | IllegalArgumentException ex) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid or expired token");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
