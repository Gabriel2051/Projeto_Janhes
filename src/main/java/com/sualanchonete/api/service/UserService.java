package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.AppUser;
import com.sualanchonete.api.dto.UserRequest;
import com.sualanchonete.api.dto.UserResponse;
import com.sualanchonete.api.repository.AppUserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final AppUserRepository repository;
    private final PasswordEncoder encoder;
    private final AuditService auditService;

    public UserService(AppUserRepository repository, PasswordEncoder encoder, AuditService auditService) {
        this.repository = repository;
        this.encoder = encoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return repository.findAll(pageable).map(this::toResponse);
    }

    @Transactional
    public UserResponse create(UserRequest request) {
        if (request.password() == null || request.password().isBlank()) {
            throw new IllegalArgumentException("Senha e obrigatoria");
        }
        validateUnique(null, request);
        AppUser user = new AppUser();
        apply(user, request);
        user.setPasswordHash(encoder.encode(request.password()));
        user = repository.save(user);
        auditService.log("CREATE", "AppUser", user.getId());
        return toResponse(user);
    }

    @Transactional
    public UserResponse update(Long id, UserRequest request) {
        AppUser user = find(id);
        validateUnique(id, request);
        apply(user, request);
        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(encoder.encode(request.password()));
        }
        auditService.log("UPDATE", "AppUser", id);
        return toResponse(repository.save(user));
    }

    private void validateUnique(Long id, UserRequest request) {
        repository.findByUsernameIgnoreCase(request.username().trim())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> { throw new IllegalArgumentException("Usuario ja existe"); });
        repository.findByEmailIgnoreCase(request.email().trim())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> { throw new IllegalArgumentException("E-mail ja existe"); });
    }

    private AppUser find(Long id) {
        return repository.findById(id).orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado"));
    }

    private void apply(AppUser user, UserRequest request) {
        user.setUsername(request.username().trim());
        user.setEmail(request.email().trim());
        user.setRole(request.role());
        user.setActive(request.active());
    }

    private UserResponse toResponse(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getRole(), user.isActive(), user.getCreatedAt());
    }
}
