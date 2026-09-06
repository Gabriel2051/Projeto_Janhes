package com.sualanchonete.api.security;

import com.sualanchonete.api.domain.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

/**
 * JWT service backed by JJWT 0.12.x.
 * Uses HS256 with a key derived from the configured secret.
 * JJWT enforces algorithm validation, preventing the "alg:none" attack.
 */
@Service
public class JwtService {

    private final SecretKey secretKey;
    private final long accessTokenMinutes;

    public JwtService(@Value("${app.security.jwt-secret}") String secret,
                      @Value("${app.security.access-token-minutes}") long accessTokenMinutes) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET deve ter pelo menos 32 caracteres");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenMinutes = accessTokenMinutes;
    }

    public String createAccessToken(AppUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessTokenMinutes * 60)))
                .signWith(secretKey)
                .compact();
    }

    /**
     * Parses and validates a JWT, returning its claims.
     * Throws {@link IllegalArgumentException} on any validation failure
     * (invalid signature, expired, malformed, wrong algorithm, etc.).
     */
    public Map<String, Object> parse(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token invalido");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Map.copyOf(claims);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Token invalido", ex);
        }
    }
}
