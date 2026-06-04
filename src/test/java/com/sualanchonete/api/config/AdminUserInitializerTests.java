package com.sualanchonete.api.config;

import com.sualanchonete.api.domain.UserRole;
import com.sualanchonete.api.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class AdminUserInitializerTests {
    @Autowired
    private AppUserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void createsInitialAdminUserInDatabase() {
        var admin = users.findByUsernameIgnoreCase("admin").orElseThrow();

        assertThat(admin.getEmail()).isEqualTo("admin@local");
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.isActive()).isTrue();
        assertThat(encoder.matches("admin12345", admin.getPasswordHash())).isTrue();
    }
}
