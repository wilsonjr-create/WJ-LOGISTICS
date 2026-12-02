package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.application.exception.DuplicateEmailException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.UserStatus;
import com.wjlogistics.backend.identity.infrastructure.persistence.mapper.UserMapper;
import com.wjlogistics.backend.identity.infrastructure.persistence.repository.UserJpaRepository;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
public class UserPersistenceAdapter implements UserRepository {

    private final UserJpaRepository repository;

    public UserPersistenceAdapter(UserJpaRepository repository) {

        this.repository = Objects.requireNonNull(
                repository, "User JPA repository is required");
    }

    @Override
    public User save(User user) {

        try {
            return UserMapper.toDomain(
                    repository.saveAndFlush(
                            UserMapper.toEntity(user)
                    )
            );

        } catch (DataIntegrityViolationException exception) {

            if (isDuplicateEmail(exception)) {

                DuplicateEmailException duplicate =
                        new DuplicateEmailException();

                duplicate.initCause(exception);

                throw duplicate;
            }

            throw exception;
        }
    }

    @Override
    public Optional<User> findById(UUID id) {

        return repository.findById(id)
                .map(UserMapper::toDomain);
    }

    @Override
    public Optional<User> findByIdForUpdate(UUID id) {

        return repository.findByIdForUpdate(id)
                .map(UserMapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {

        return repository.findByEmail(normalizeEmail(email))
                .map(UserMapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {

        return repository.existsByEmail(
                normalizeEmail(email)
        );
    }

    @Override
    public List<User> findAll() {

        return repository.findAll()
                .stream()
                .map(UserMapper::toDomain)
                .toList();
    }

    @Override
    public List<User> findByRole(UserRole role) {

        Objects.requireNonNull(role, "Role is required");

        return repository.findByRole(role)
                .stream()
                .map(UserMapper::toDomain)
                .toList();
    }

    @Override
    public List<User> findByStatus(UserStatus status) {

        Objects.requireNonNull(status, "Status is required");

        return repository.findByStatus(status)
                .stream()
                .map(UserMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {

        return repository.count();
    }

    private static String normalizeEmail(String email) {

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Email is required");
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isDuplicateEmail(Throwable exception) {

        Throwable cause = exception;

        while (cause != null) {

            if (cause instanceof ConstraintViolationException violation
                    && "uk_users_email".equals(violation.getConstraintName())
                    && "23505".equals(violation.getSQLState())) {

                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }
}
