package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenFamilyJpaEntity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenFamilyMapperTest {

    private static final UUID ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");

    private static final UUID USER_ID =
            UUID.fromString("20000000-0000-4000-8000-000000000001");

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T12:00:00.123456Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plus(7, ChronoUnit.DAYS);

    private static final Instant REVOKED_AT =
            CREATED_AT.plusSeconds(60);

    private static final RefreshTokenRevocationReason REASON =
            RefreshTokenRevocationReason.TOKEN_REUSE;

    private RefreshTokenFamily activeFamily() {

        return RefreshTokenFamily.restore(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );
    }

    private RefreshTokenFamily revokedFamily() {

        return RefreshTokenFamily.restore(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                REVOKED_AT,
                REASON
        );
    }

    private void assertSameState(
            RefreshTokenFamily expected,
            RefreshTokenFamily actual
    ) {

        assertAll(
                () -> assertEquals(
                        expected.getId(),
                        actual.getId()
                ),
                () -> assertEquals(
                        expected.getUserId(),
                        actual.getUserId()
                ),
                () -> assertEquals(
                        expected.getCreatedAt(),
                        actual.getCreatedAt()
                ),
                () -> assertEquals(
                        expected.getExpiresAt(),
                        actual.getExpiresAt()
                ),
                () -> assertEquals(
                        expected.getRevokedAt(),
                        actual.getRevokedAt()
                ),
                () -> assertEquals(
                        expected.getRevocationReason(),
                        actual.getRevocationReason()
                ),
                () -> assertEquals(
                        expected.isRevoked(),
                        actual.isRevoked()
                )
        );
    }

    @Test
    void shouldMapActiveFamilyToEntity() {

        var entity =
                RefreshTokenFamilyMapper.toEntity(
                        activeFamily()
                );

        assertAll(
                () -> assertEquals(ID, entity.getId()),
                () -> assertEquals(USER_ID, entity.getUserId()),
                () -> assertEquals(
                        CREATED_AT,
                        entity.getCreatedAt()
                ),
                () -> assertEquals(
                        EXPIRES_AT,
                        entity.getExpiresAt()
                ),
                () -> assertNull(entity.getRevokedAt()),
                () -> assertNull(entity.getRevocationReason())
        );
    }

    @Test
    void shouldMapRevokedFamilyToEntity() {

        var entity =
                RefreshTokenFamilyMapper.toEntity(
                        revokedFamily()
                );

        assertAll(
                () -> assertEquals(ID, entity.getId()),
                () -> assertEquals(USER_ID, entity.getUserId()),
                () -> assertEquals(
                        CREATED_AT,
                        entity.getCreatedAt()
                ),
                () -> assertEquals(
                        EXPIRES_AT,
                        entity.getExpiresAt()
                ),
                () -> assertEquals(
                        REVOKED_AT,
                        entity.getRevokedAt()
                ),
                () -> assertEquals(
                        REASON,
                        entity.getRevocationReason()
                )
        );
    }

    @Test
    void shouldRestoreActiveFamilyFromEntity() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );

        var restored =
                RefreshTokenFamilyMapper.toDomain(entity);

        assertSameState(activeFamily(), restored);

        assertTrue(restored.isActive(CREATED_AT));
    }

    @Test
    void shouldRestoreRevokedFamilyFromEntity() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                REVOKED_AT,
                REASON
        );

        var restored =
                RefreshTokenFamilyMapper.toDomain(entity);

        assertSameState(revokedFamily(), restored);

        assertTrue(restored.isRevoked());
        assertFalse(restored.isActive(REVOKED_AT));
    }

    @Test
    void shouldPreserveActiveFamilyDuringRoundTrip() {

        var original = activeFamily();

        var restored = RefreshTokenFamilyMapper.toDomain(
                RefreshTokenFamilyMapper.toEntity(original)
        );

        assertSameState(original, restored);

        assertNotSame(original, restored);
    }

    @Test
    void shouldPreserveRevokedFamilyDuringRoundTrip() {

        var original = revokedFamily();

        var restored = RefreshTokenFamilyMapper.toDomain(
                RefreshTokenFamilyMapper.toEntity(original)
        );

        assertSameState(original, restored);

        assertNotSame(original, restored);

        restored.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                REVOKED_AT.plusSeconds(60)
        );

        assertEquals(
                REVOKED_AT,
                restored.getRevokedAt()
        );

        assertEquals(
                REASON,
                restored.getRevocationReason()
        );
    }

    @Test
    void shouldPreserveTimestampPrecision() {

        Instant preciseCreatedAt =
                Instant.parse(
                        "2026-01-01T12:00:00.123456789Z"
                );

        Instant preciseExpiresAt =
                preciseCreatedAt.plus(7, ChronoUnit.DAYS);

        var original = new RefreshTokenFamily(
                USER_ID,
                preciseCreatedAt,
                preciseExpiresAt
        );

        var restored = RefreshTokenFamilyMapper.toDomain(
                RefreshTokenFamilyMapper.toEntity(original)
        );

        assertEquals(
                preciseCreatedAt,
                restored.getCreatedAt()
        );

        assertEquals(
                preciseExpiresAt,
                restored.getExpiresAt()
        );

        assertSameState(original, restored);
    }

    @Test
    void shouldRejectNullDomain() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenFamilyMapper.toEntity(null)
        );
    }

    @Test
    void shouldRejectNullEntity() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenFamilyMapper.toDomain(null)
        );
    }

    @Test
    void shouldRejectEntityWithNullIdentifier() {

        var entity = new RefreshTokenFamilyJpaEntity(
                null,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }

    @Test
    void shouldRejectEntityWithNullUserIdentifier() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                null,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }

    @Test
    void shouldRejectEntityWithInvalidExpiration() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                CREATED_AT,
                null,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }

    @Test
    void shouldRejectRevocationWithoutReason() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                REVOKED_AT,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }

    @Test
    void shouldRejectReasonWithoutRevocation() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                REASON
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }

    @Test
    void shouldRejectRevocationBeforeCreation() {

        var entity = new RefreshTokenFamilyJpaEntity(
                ID,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                CREATED_AT.minusNanos(1),
                REASON
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamilyMapper.toDomain(entity)
        );
    }
}
