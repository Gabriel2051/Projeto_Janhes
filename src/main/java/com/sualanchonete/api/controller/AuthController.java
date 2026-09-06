package com.sualanchonete.api.controller;

import com.sualanchonete.api.dto.AuthResponse;
import com.sualanchonete.api.dto.LoginRequest;
import com.sualanchonete.api.security.LoginRateLimiter;
import com.sualanchonete.api.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginRateLimiter rateLimiter;
    private final int refreshDays;
    private final boolean cookieSecure;

    public AuthController(AuthService authService,
                          LoginRateLimiter rateLimiter,
                          @Value("${app.security.refresh-token-days}") int refreshDays,
                          @Value("${app.security.cookie-secure:true}") boolean cookieSecure) {
        this.authService = authService;
        this.rateLimiter = rateLimiter;
        this.refreshDays = refreshDays;
        this.cookieSecure = cookieSecure;
    }

    @GetMapping("/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request,
                       HttpServletRequest httpRequest,
                       HttpServletResponse response) {
        String identifier = request.username().toLowerCase();

        if (rateLimiter.isBlocked(identifier)) {
            long wait = rateLimiter.secondsUntilUnblocked(identifier);
            throw new IllegalArgumentException(
                    "Conta temporariamente bloqueada por excesso de tentativas. Tente novamente em " + wait + "s.");
        }

        try {
            var result = authService.login(request.username(), request.password());
            rateLimiter.recordSuccess(identifier);
            response.addCookie(refreshCookie(result.refreshToken(), refreshDays * 24 * 60 * 60));
            return result.response();
        } catch (Exception ex) {
            rateLimiter.recordFailure(identifier);
            throw ex;
        }
    }

    @PostMapping("/refresh")
    AuthResponse refresh(@CookieValue(name = "JANHES_REFRESH", required = false) String refreshToken) {
        return authService.refresh(refreshToken);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = "JANHES_REFRESH", required = false) String refreshToken,
                                HttpServletResponse response) {
        authService.logout(refreshToken);
        response.addCookie(refreshCookie("", 0));
        return ResponseEntity.noContent().build();
    }

    private Cookie refreshCookie(String value, int maxAge) {
        Cookie cookie = new Cookie("JANHES_REFRESH", value);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/api/auth");
        cookie.setMaxAge(maxAge);
        cookie.setAttribute("SameSite", "Strict");
        return cookie;
    }
}
