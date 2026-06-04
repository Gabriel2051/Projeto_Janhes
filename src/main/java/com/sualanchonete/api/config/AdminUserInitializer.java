package com.sualanchonete.api.config;

import com.sualanchonete.api.domain.AppUser;
import com.sualanchonete.api.domain.UserRole;
import com.sualanchonete.api.repository.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Locale;
import java.util.Optional;

@Configuration
public class AdminUserInitializer {
    @Bean
    CommandLineRunner createInitialAdmin(AppUserRepository users,
                                         PasswordEncoder encoder,
                                         @Value("${app.security.admin-username}") String username,
                                         @Value("${app.security.admin-password}") String password) {
        return args -> {
            String normalizedUsername = username == null ? "" : username.trim();
            if (normalizedUsername.isBlank()) {
                throw new IllegalStateException("app.security.admin-username must be configured");
            }
            if (password == null || password.isBlank()) {
                throw new IllegalStateException("app.security.admin-password must be configured");
            }

            String adminEmail = normalizedUsername.toLowerCase(Locale.ROOT) + "@local";
            Optional<AppUser> userByUsername = users.findByUsernameIgnoreCase(normalizedUsername);
            Optional<AppUser> userByEmail = users.findByEmailIgnoreCase(adminEmail);
            if (userByUsername.isEmpty() && userByEmail.isPresent()) {
                throw new IllegalStateException("Nao foi possivel criar o usuario admin porque o e-mail " + adminEmail + " ja esta em uso");
            }
            AppUser user = userByUsername.orElseGet(() -> userByEmail.orElseGet(AppUser::new));

            user.setUsername(normalizedUsername);
            user.setEmail(adminEmail);
            user.setPasswordHash(encoder.encode(password));
            user.setRole(UserRole.ADMIN);
            user.setActive(true);
            users.save(user);
        };
    }
}
