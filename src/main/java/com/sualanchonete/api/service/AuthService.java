package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.AppUser;
import com.sualanchonete.api.domain.RefreshToken;
import com.sualanchonete.api.dto.AuthResponse;
import com.sualanchonete.api.repository.AppUserRepository;
import com.sualanchonete.api.repository.RefreshTokenRepository;
import com.sualanchonete.api.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

@Service
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final AppUserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final SecureRandom random = new SecureRandom();
    private final long refreshDays;

    public AuthService(AuthenticationManager authenticationManager,
                       AppUserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       JwtService jwtService,
                       AuditService auditService,
                       @Value("${app.security.refresh-token-days}") long refreshDays) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.refreshDays = refreshDays;
    }

    @Transactional
    public LoginResult login(String username, String password) {
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, password));
        AppUser user = userRepository.findByUsernameIgnoreCase(username).orElseThrow();
        // Revoke any existing active sessions before issuing a new token
        refreshTokenRepository.revokeAllActiveByUser(user.getId(), LocalDateTime.now());
        String refresh = newRefreshToken(user);
        auditService.log("LOGIN", "AppUser", user.getId());
        return new LoginResult(new AuthResponse(jwtService.createAccessToken(user), user.getUsername(), user.getRole()), refresh);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new IllegalArgumentException("Sessao expirada");
        }
        RefreshToken refreshToken = refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .filter(token -> token.getRevokedAt() == null && token.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new IllegalArgumentException("Sessao expirada"));
        AppUser user = refreshToken.getUser();
        return new AuthResponse(jwtService.createAccessToken(user), user.getUsername(), user.getRole());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken)).ifPresent(token -> {
            token.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(token);
        });
    }

    private String newRefreshToken(AppUser user) {
        byte[] bytes = new byte[48];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(hash(raw));
        refreshToken.setExpiresAt(LocalDateTime.now().plusDays(refreshDays));
        refreshTokenRepository.save(refreshToken);
        return raw;
    }

    private String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao proteger refresh token", ex);
        }
    }

    public record LoginResult(AuthResponse response, String refreshToken) {
    }
}
