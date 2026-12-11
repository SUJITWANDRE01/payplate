package com.payplate.apigetway.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthGatewayFilter implements GlobalFilter, Ordered {

    private static final Set<String> ADMIN_ONLY = Set.of("Admin");
    private static final Set<String> USER_OR_ADMIN = Set.of("User", "Admin");
    private static final Set<String> KITCHEN_OR_STAFF = Set.of("Admin", "Cook", "Waiter");
    private static final Set<String> ALL_ROLES = Set.of("Admin", "User", "Cook", "Waiter");

    private final SecretKey signingKey;

    public JwtAuthGatewayFilter(@Value("${jwt.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        HttpMethod method = request.getMethod();
        String path = request.getURI().getPath();

        if (HttpMethod.OPTIONS.equals(method) || isPublicRoute(method, path)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(authHeader.substring(7))
                    .getPayload();
            if (!"AUTH".equals(claims.get("type", String.class))) {
                return reject(exchange, HttpStatus.UNAUTHORIZED);
            }
        } catch (JwtException | IllegalArgumentException ex) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        String role = claims.get("role", String.class);
        if (role == null || !isRoleAuthorized(method, path, role)) {
            return reject(exchange, HttpStatus.FORBIDDEN);
        }

        Number userId = claims.get("userid", Number.class);
        ServerHttpRequest mutated = request.mutate()
                .headers(h -> {
                    h.remove("X-User-Id");
                    h.remove("X-User-Name");
                    h.remove("X-User-Role");
                    if (userId != null) {
                        h.add("X-User-Id", String.valueOf(userId.intValue()));
                    }
                    if (claims.getSubject() != null) {
                        h.add("X-User-Name", claims.getSubject());
                    }
                    h.add("X-User-Role", role);
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    private boolean isPublicRoute(HttpMethod method, String path) {
        if (HttpMethod.GET.equals(method) && path.startsWith("/images/")) {
            return true;
        }
        if (HttpMethod.POST.equals(method) && (
                path.equals("/api/user/login")
                        || path.equals("/api/user/register")
                        || path.equals("/api/user/verify")
                        || path.equals("/api/user/update"))) {
            return true;
        }
        return HttpMethod.GET.equals(method) && (
                path.equals("/api/user/questions")
                        || path.equals("/api/user/check-username")
                        || path.startsWith("/api/user/forgot/"));
    }

    private boolean isRoleAuthorized(HttpMethod method, String path, String role) {
        // User service admin routes
        if (path.equals("/api/user/staff")
                || path.equals("/api/user/getstaff")
                || path.equals("/api/user/register-staff")
                || path.startsWith("/api/user/deleteStaff/")
                || path.startsWith("/api/user/getusername/")) {
            return ADMIN_ONLY.contains(role);
        }

        // Menu mutations -> Admin only
        if (path.startsWith("/Menu/")) {
            if (HttpMethod.GET.equals(method)) {
                return ALL_ROLES.contains(role);
            }
            return ADMIN_ONLY.contains(role);
        }

        // Order routes
        if (path.equals("/orders/kitchen")) {
            return KITCHEN_OR_STAFF.contains(role);
        }
        if (path.equals("/orders/updateStatus")) {
            return KITCHEN_OR_STAFF.contains(role);
        }
        if (path.equals("/orders/confirm")
                || path.equals("/orders/update")
                || path.startsWith("/orders/user/")) {
            return USER_OR_ADMIN.contains(role);
        }

        // Billing routes
        if (path.equals("/api/billing/generate") || path.equals("/api/billing/status-map")) {
            return ADMIN_ONLY.contains(role);
        }
        if (path.startsWith("/api/billing/by-order/") || path.startsWith("/api/billing/pay/")) {
            return USER_OR_ADMIN.contains(role);
        }

        // Discount routes
        if (path.startsWith("/api/discounts")) {
            if (HttpMethod.GET.equals(method)) {
                return ALL_ROLES.contains(role);
            }
            return ADMIN_ONLY.contains(role);
        }

        // Feedback routes
        if (path.startsWith("/api/feedbacks")) {
            if (HttpMethod.POST.equals(method)) {
                return List.of("User").contains(role);
            }
            return ADMIN_ONLY.contains(role);
        }

        return ALL_ROLES.contains(role);
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }
}
