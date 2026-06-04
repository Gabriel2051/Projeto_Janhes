package com.sualanchonete.api.controller;

import com.sualanchonete.api.dto.AuthResponse;
import com.sualanchonete.api.dto.LoginRequest;
import com.sualanchonete.api.service.AuthService;
import jakarta.servlet.http.Cookie;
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
    private final int refreshDays;

    public AuthController(AuthService authService, @Value("${app.security.refresh-token-days}") int refreshDays) {
        this.authService = authService;
        this.refreshDays = refreshDays;
    }

    @GetMapping("/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        var result = authService.login(request.username(), request.password());
        response.addCookie(refreshCookie(result.refreshToken(), refreshDays * 24 * 60 * 60));
        return result.response();
    }

    @PostMapping("/refresh")
    AuthResponse refresh(@CookieValue(name = "JANHES_REFRESH", required = false) String refreshToken) {
        return authService.refresh(refreshToken);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = "JANHES_REFRESH", required = false) String refreshToken, HttpServletResponse response) {
        authService.logout(refreshToken);
        response.addCookie(refreshCookie("", 0));
        return ResponseEntity.noContent().build();
    }

    private Cookie refreshCookie(String value, int maxAge) {
        Cookie cookie = new Cookie("JANHES_REFRESH", value);
        cookie.setHttpOnly(true);
        cookie.setSecure(false);
        cookie.setPath("/api/auth");
        cookie.setMaxAge(maxAge);
        cookie.setAttribute("SameSite", "Strict");
        return cookie;
    }
}
