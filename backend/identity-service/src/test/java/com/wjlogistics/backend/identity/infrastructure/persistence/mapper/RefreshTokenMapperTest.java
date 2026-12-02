package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenJpaEntity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenMapperTest {

    private static final UUID ID =
            UUID.fromString("30000000-0000-4000-8000-000000000001");

    private static final UUID FAMILY_ID =
            UUID.fromString("40000000-0000-4000-8000-000000000001");

    private static final String TOKEN_HASH =
            "0123456789abcdef".repeat(4);

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T12:00:00.123456Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plus(7, ChronoUnit.DAYS);

    private static final Instant CONSUMED_AT =
            CREATED_AT.plusSeconds(60);

    private RefreshToken unconsumedToken() {

        return RefreshToken.restore(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                null
        );
    }

    private RefreshToken consumedToken() {

        return RefreshToken.restore(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                CONSUMED_AT
        );
    }

    private RefreshTokenJpaEntity entity(
            UUID id,
            UUID familyId,
            String hash,
            Instant createdAt,
            Instant expiresAt,
            Instant consumedAt
    ) {

        return new RefreshTokenJpaEntity(
                id,
                familyId,
                hash,
                createdAt,
                expiresAt,
                consumedAt
        );
    }

    private void assertSameState(
            RefreshToken expected,
            RefreshToken actual
    ) {

        assertAll(
                () -> assertEquals(
                        expected.getId(),
                        actual.getId()
                ),
                () -> assertEquals(
                        expected.getFamilyId(),
                        actual.getFamilyId()
                ),
                () -> assertEquals(
                        expected.getTokenHash(),
                        actual.getTokenHash()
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
                        expected.getConsumedAt(),
                        actual.getConsumedAt()
                ),
                () -> assertEquals(
                        expected.isConsumed(),
                        actual.isConsumed()
                )
        );
    }

    @Test
    void shouldMapUnconsumedTokenToEntity() {

        var result = RefreshTokenMapper.toEntity(
                unconsumedToken()
        );

        assertAll(
                () -> assertEquals(ID, result.getId()),
                () -> assertEquals(
                        FAMILY_ID,
                        result.getFamilyId()
                ),
                () -> assertEquals(
                        TOKEN_HASH,
                        result.getTokenHash()
                ),
                () -> assertEquals(
                        CREATED_AT,
                        result.getCreatedAt()
                ),
                () -> assertEquals(
                        EXPIRES_AT,
                        result.getExpiresAt()
                ),
                () -> assertNull(result.getConsumedAt())
        );
    }

    @Test
    void shouldMapConsumedTokenToEntity() {

        var result = RefreshTokenMapper.toEntity(
                consumedToken()
        );

        assertAll(
                () -> assertEquals(ID, result.getId()),
                () -> assertEquals(
                        FAMILY_ID,
                        result.getFamilyId()
                ),
                () -> assertEquals(
                        TOKEN_HASH,
                        result.getTokenHash()
                ),
                () -> assertEquals(
                        CREATED_AT,
                        result.getCreatedAt()
                ),
                () -> assertEquals(
                        EXPIRES_AT,
                        result.getExpiresAt()
                ),
                () -> assertEquals(
                        CONSUMED_AT,
                        result.getConsumedAt()
                )
        );
    }

    @Test
    void shouldRestoreUnconsumedTokenFromEntity() {

        var result = RefreshTokenMapper.toDomain(
                entity(
                        ID,
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        null
                )
        );

        assertSameState(unconsumedToken(), result);

        assertFalse(result.isConsumed());
        assertTrue(result.isUsable(CREATED_AT));
    }

    @Test
    void shouldRestoreConsumedTokenFromEntity() {

        var result = RefreshTokenMapper.toDomain(
                entity(
                        ID,
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        CONSUMED_AT
                )
        );

        assertSameState(consumedToken(), result);

        assertTrue(result.isConsumed());
        assertFalse(result.isUsable(CONSUMED_AT));
    }

    @Test
    void shouldPreserveUnconsumedTokenDuringRoundTrip() {

        var original = unconsumedToken();

        var result = RefreshTokenMapper.toDomain(
                RefreshTokenMapper.toEntity(original)
        );

        assertSameState(original, result);

        assertNotSame(original, result);
    }

    @Test
    void shouldPreserveConsumedTokenDuringRoundTrip() {

        var original = consumedToken();

        var result = RefreshTokenMapper.toDomain(
                RefreshTokenMapper.toEntity(original)
        );

        assertSameState(original, result);

        assertNotSame(original, result);
    }

    @Test
    void shouldPreserveTimestampPrecision() {

        Instant preciseCreatedAt =
                Instant.parse(
                        "2026-01-01T12:00:00.123456789Z"
                );

        Instant preciseExpiresAt =
                preciseCreatedAt.plus(7, ChronoUnit.DAYS);

        Instant preciseConsumedAt =
                preciseCreatedAt.plusSeconds(60);

        var original = RefreshToken.restore(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                preciseCreatedAt,
                preciseExpiresAt,
                preciseConsumedAt
        );

        var result = RefreshTokenMapper.toDomain(
                RefreshTokenMapper.toEntity(original)
        );

        assertSameState(original, result);

        assertEquals(
                preciseCreatedAt,
                result.getCreatedAt()
        );

        assertEquals(
                preciseExpiresAt,
                result.getExpiresAt()
        );

        assertEquals(
                preciseConsumedAt,
                result.getConsumedAt()
        );
    }

    @Test
    void shouldPreserveExpiredTokenState() {

        var original = unconsumedToken();

        var result = RefreshTokenMapper.toDomain(
                RefreshTokenMapper.toEntity(original)
        );

        assertFalse(result.isConsumed());

        assertTrue(result.isExpired(EXPIRES_AT));

        assertFalse(result.isUsable(EXPIRES_AT));

        assertSameState(original, result);
    }

    @Test
    void shouldRejectNullDomain() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toEntity(null)
        );
    }

    @Test
    void shouldRejectNullEntity() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(null)
        );
    }

    @Test
    void shouldRejectNullIdentifier() {

        var invalid = entity(
                null,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectNullFamilyIdentifier() {

        var invalid = entity(
                ID,
                null,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectNullTokenHash() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                null,
                CREATED_AT,
                EXPIRES_AT,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectInvalidTokenHash() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                "g".repeat(64),
                CREATED_AT,
                EXPIRES_AT,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectNullCreationTimestamp() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                null,
                EXPIRES_AT,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectNullExpirationTimestamp() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                null,
                null
        );

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectInvalidExpiration() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                CREATED_AT,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectConsumptionBeforeCreation() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                CREATED_AT.minusNanos(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectConsumptionAtExpiration() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                EXPIRES_AT
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRejectConsumptionAfterExpiration() {

        var invalid = entity(
                ID,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                EXPIRES_AT.plusNanos(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenMapper.toDomain(invalid)
        );
    }

    @Test
    void shouldRedactTokenHashFromStringRepresentations() {

        var original = consumedToken();

        var persisted = RefreshTokenMapper.toEntity(original);

        var restored = RefreshTokenMapper.toDomain(persisted);

        assertAll(
                () -> assertFalse(
                        original.toString().contains(TOKEN_HASH)
                ),
                () -> assertFalse(
                        persisted.toString().contains(TOKEN_HASH)
                ),
                () -> assertFalse(
                        restored.toString().contains(TOKEN_HASH)
                ),
                () -> assertTrue(
                        original.toString().contains("REDACTED")
                ),
                () -> assertTrue(
                        persisted.toString().contains("REDACTED")
                ),
                () -> assertTrue(
                        restored.toString().contains("REDACTED")
                )
        );
    }

    @Test
    void shouldPreventRepeatedConsumptionAfterRestoration() {

        var restored = RefreshTokenMapper.toDomain(
                RefreshTokenMapper.toEntity(consumedToken())
        );

        assertThrows(
                IllegalStateException.class,
                () -> restored.consume(
                        CONSUMED_AT.plusSeconds(1)
                )
        );

        assertTrue(restored.isConsumed());

        assertEquals(
                CONSUMED_AT,
                restored.getConsumedAt()
        );
    }
}
