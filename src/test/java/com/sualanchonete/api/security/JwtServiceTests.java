package com.sualanchonete.api.security;

import com.sualanchonete.api.domain.AppUser;
import com.sualanchonete.api.domain.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTests {
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("super-secret-key-that-is-at-least-32-chars-long!", 15);
    }

    @Test
    void generatesAndParsesValidToken() {
        AppUser user = new AppUser();
        user.setId(10L);
        user.setUsername("maria");
        user.setRole(UserRole.GERENTE);

        String token = jwtService.createAccessToken(user);
        assertThat(token).isNotEmpty();

        Map<String, Object> claims = jwtService.parse(token);
        assertThat(claims.get("sub")).isEqualTo("maria");
        assertThat(claims.get("role")).isEqualTo("GERENTE");
        assertThat(((Number) claims.get("uid")).longValue()).isEqualTo(10L);
    }

    @Test
    void rejectsTamperedToken() {
        AppUser user = new AppUser();
        user.setId(10L);
        user.setUsername("maria");
        user.setRole(UserRole.GERENTE);

        String token = jwtService.createAccessToken(user);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".invalidSignature";

        assertThatThrownBy(() -> jwtService.parse(tampered))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Token invalido");
    }

    @Test
    void rejectsNullOrEmptyToken() {
        assertThatThrownBy(() -> jwtService.parse(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Token invalido");

        assertThatThrownBy(() -> jwtService.parse("   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Token invalido");
    }
}
