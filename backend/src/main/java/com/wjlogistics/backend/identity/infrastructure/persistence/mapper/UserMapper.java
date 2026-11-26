package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.UserJpaEntity;

import java.util.Objects;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserJpaEntity toEntity(User user) {

        Objects.requireNonNull(user, "User is required");

        return new UserJpaEntity(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt()
        );
    }

    public static User toDomain(UserJpaEntity entity) {

        Objects.requireNonNull(entity, "User entity is required");

        return User.restore(
                entity.getId(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getPasswordHash(),
                entity.getRole(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getLastLoginAt()
        );
    }
}
