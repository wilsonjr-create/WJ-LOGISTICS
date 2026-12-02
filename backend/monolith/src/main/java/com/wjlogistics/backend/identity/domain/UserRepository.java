package com.wjlogistics.backend.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    User save(User user);

    Optional<User> findById(UUID id);

    Optional<User> findByIdForUpdate(UUID id);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findAll();

    List<User> findByRole(UserRole role);

    List<User> findByStatus(UserStatus status);

    long count();
}
