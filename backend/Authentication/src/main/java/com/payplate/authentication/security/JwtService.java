package com.payplate.authentication.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.payplate.authentication.Entity.User;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private static final String CLAIM_USER_ID = "userid";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_ROLE_ID = "roleid";
    private static final String CLAIM_TYPE = "type";
    private static final String TYPE_AUTH = "AUTH";
    private static final String TYPE_RESET = "PASSWORD_RESET";

    private final SecretKey signingKey;
    private final long authExpirationMs;
    private final long resetExpirationMs;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms:86400000}") long authExpirationMs,
            @Value("${jwt.reset-expiration-ms:600000}") long resetExpirationMs) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.authExpirationMs = authExpirationMs;
        this.resetExpirationMs = resetExpirationMs;
    }

    public String generateAuthToken(User user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + authExpirationMs);

        String roleName = user.getRole() != null ? user.getRole().getRolename() : "User";
        Integer roleId = user.getRole() != null ? user.getRole().getRoleid() : 2;

        return Jwts.builder()
                .subject(user.getUsername())
                .claim(CLAIM_USER_ID, user.getUserid())
                .claim(CLAIM_ROLE, roleName)
                .claim(CLAIM_ROLE_ID, roleId)
                .claim(CLAIM_TYPE, TYPE_AUTH)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public String generateResetToken(String username) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + resetExpirationMs);

        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_TYPE, TYPE_RESET)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAuthToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (!TYPE_AUTH.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new JwtException("Invalid token type");
        }
        return claims;
    }

    public boolean validateResetToken(String token, String username) {
        if (token == null || token.isBlank() || username == null) {
            return false;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return TYPE_RESET.equals(claims.get(CLAIM_TYPE, String.class))
                    && username.equals(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
