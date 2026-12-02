package com.wjlogistics.backend.identity.domain.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenTest {

    private static final UUID FAMILY_ID =
            UUID.fromString("12345678-1234-1234-1234-123456789012");

    private static final String TOKEN_HASH =
            "a1".repeat(32);

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T12:00:00Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plusSeconds(604800);

    private RefreshToken createToken() {

        return new RefreshToken(
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT
        );
    }

    @Test
    void shouldCreateValidToken() {

        RefreshToken token = createToken();

        assertAll(
                () -> assertNotNull(token.getId()),
                () -> assertEquals(FAMILY_ID, token.getFamilyId()),
                () -> assertEquals(TOKEN_HASH, token.getTokenHash()),
                () -> assertEquals(CREATED_AT, token.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, token.getExpiresAt()),
                () -> assertNull(token.getConsumedAt()),
                () -> assertFalse(token.isConsumed()),
                () -> assertTrue(token.isUsable(CREATED_AT))
        );
    }

    @Test
    void shouldGenerateUniqueTokenIds() {

        assertNotEquals(
                createToken().getId(),
                createToken().getId()
        );
    }

    @Test
    void shouldRejectNullFamilyId() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshToken(
                        null,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectNullCreationTimestamp() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        TOKEN_HASH,
                        null,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectNullExpirationTimestamp() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        null
                )
        );
    }

    @Test
    void shouldRejectExpirationEqualToCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        CREATED_AT
                )
        );
    }

    @Test
    void shouldRejectExpirationBeforeCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        CREATED_AT.minusNanos(1)
                )
        );
    }

    @Test
    void shouldRejectNullHash() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        null,
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "invalid-hash"})
    void shouldRejectInvalidHash(String hash) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        hash,
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectShortHash() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        "a".repeat(63),
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectLongHash() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        "a".repeat(65),
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectUppercaseHash() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        "A".repeat(64),
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectNonHexadecimalHash() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        "g".repeat(64),
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectHashWithTrailingWhitespace() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshToken(
                        FAMILY_ID,
                        TOKEN_HASH + "\n",
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldBeUsableAtCreation() {

        RefreshToken token = createToken();

        assertTrue(token.isUsable(CREATED_AT));
        assertFalse(token.isExpired(CREATED_AT));
    }

    @Test
    void shouldNotBeUsableBeforeCreation() {

        assertFalse(
                createToken().isUsable(
                        CREATED_AT.minusNanos(1)
                )
        );
    }

    @Test
    void shouldBeUsableImmediatelyBeforeExpiration() {

        RefreshToken token = createToken();

        Instant now = EXPIRES_AT.minusNanos(1);

        assertTrue(token.isUsable(now));
        assertFalse(token.isExpired(now));
    }

    @Test
    void shouldExpireExactlyAtExpirationTimestamp() {

        RefreshToken token = createToken();

        assertTrue(token.isExpired(EXPIRES_AT));
        assertFalse(token.isUsable(EXPIRES_AT));
    }

    @Test
    void shouldRemainExpiredAfterExpiration() {

        RefreshToken token = createToken();

        Instant now = EXPIRES_AT.plusSeconds(1);

        assertTrue(token.isExpired(now));
        assertFalse(token.isUsable(now));
        assertFalse(token.isConsumed());
        assertNull(token.getConsumedAt());
    }

    @Test
    void shouldConsumeValidToken() {

        RefreshToken token = createToken();

        Instant consumedAt = CREATED_AT.plusSeconds(60);

        token.consume(consumedAt);

        assertAll(
                () -> assertTrue(token.isConsumed()),
                () -> assertEquals(consumedAt, token.getConsumedAt()),
                () -> assertFalse(token.isUsable(consumedAt)),
                () -> assertEquals(EXPIRES_AT, token.getExpiresAt()),
                () -> assertEquals(TOKEN_HASH, token.getTokenHash()),
                () -> assertEquals(FAMILY_ID, token.getFamilyId())
        );
    }

    @Test
    void shouldRejectSecondConsumption() {

        RefreshToken token = createToken();

        Instant firstConsumption = CREATED_AT.plusSeconds(60);

        token.consume(firstConsumption);

        assertThrows(
                IllegalStateException.class,
                () -> token.consume(firstConsumption.plusSeconds(1))
        );

        assertTrue(token.isConsumed());

        assertEquals(
                firstConsumption,
                token.getConsumedAt()
        );
    }

    @Test
    void shouldRejectConsumptionBeforeCreation() {

        RefreshToken token = createToken();

        assertThrows(
                IllegalStateException.class,
                () -> token.consume(CREATED_AT.minusNanos(1))
        );

        assertFalse(token.isConsumed());
        assertNull(token.getConsumedAt());
    }

    @Test
    void shouldRejectConsumptionAtExpiration() {

        RefreshToken token = createToken();

        assertThrows(
                IllegalStateException.class,
                () -> token.consume(EXPIRES_AT)
        );

        assertFalse(token.isConsumed());
        assertNull(token.getConsumedAt());
    }

    @Test
    void shouldRejectConsumptionAfterExpiration() {

        RefreshToken token = createToken();

        assertThrows(
                IllegalStateException.class,
                () -> token.consume(EXPIRES_AT.plusSeconds(1))
        );

        assertFalse(token.isConsumed());
        assertNull(token.getConsumedAt());
    }

    @Test
    void shouldRejectNullConsumptionTimestamp() {

        RefreshToken token = createToken();

        assertThrows(
                NullPointerException.class,
                () -> token.consume(null)
        );

        assertFalse(token.isConsumed());
        assertNull(token.getConsumedAt());
    }

    @Test
    void shouldRestoreUnconsumedToken() {

        UUID id = UUID.randomUUID();

        RefreshToken token = RefreshToken.restore(
                id,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                null
        );

        assertAll(
                () -> assertEquals(id, token.getId()),
                () -> assertEquals(FAMILY_ID, token.getFamilyId()),
                () -> assertEquals(TOKEN_HASH, token.getTokenHash()),
                () -> assertEquals(CREATED_AT, token.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, token.getExpiresAt()),
                () -> assertNull(token.getConsumedAt()),
                () -> assertTrue(token.isUsable(CREATED_AT))
        );
    }

    @Test
    void shouldRestoreConsumedToken() {

        UUID id = UUID.randomUUID();

        Instant consumedAt = CREATED_AT.plusSeconds(60);

        RefreshToken token = RefreshToken.restore(
                id,
                FAMILY_ID,
                TOKEN_HASH,
                CREATED_AT,
                EXPIRES_AT,
                consumedAt
        );

        assertAll(
                () -> assertEquals(id, token.getId()),
                () -> assertEquals(FAMILY_ID, token.getFamilyId()),
                () -> assertEquals(TOKEN_HASH, token.getTokenHash()),
                () -> assertEquals(CREATED_AT, token.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, token.getExpiresAt()),
                () -> assertEquals(consumedAt, token.getConsumedAt()),
                () -> assertTrue(token.isConsumed()),
                () -> assertFalse(token.isUsable(consumedAt))
        );
    }

    @Test
    void shouldRejectRestorationWithoutId() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshToken.restore(
                        null,
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        null
                )
        );
    }

    @Test
    void shouldRejectRestorationWithConsumptionBeforeCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshToken.restore(
                        UUID.randomUUID(),
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        CREATED_AT.minusNanos(1)
                )
        );
    }

    @Test
    void shouldRejectRestorationWithConsumptionAtExpiration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshToken.restore(
                        UUID.randomUUID(),
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectRestorationWithConsumptionAfterExpiration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshToken.restore(
                        UUID.randomUUID(),
                        FAMILY_ID,
                        TOKEN_HASH,
                        CREATED_AT,
                        EXPIRES_AT,
                        EXPIRES_AT.plusSeconds(1)
                )
        );
    }

    @Test
    void shouldRejectNullTimestampWhenCheckingExpiration() {

        assertThrows(
                NullPointerException.class,
                () -> createToken().isExpired(null)
        );
    }

    @Test
    void shouldRejectNullTimestampWhenCheckingUsability() {

        assertThrows(
                NullPointerException.class,
                () -> createToken().isUsable(null)
        );
    }

    @Test
    void shouldRedactHashFromStringRepresentation() {

        RefreshToken token = createToken();

        String representation = token.toString();

        assertTrue(representation.contains(token.getId().toString()));
        assertTrue(representation.contains("tokenHash=REDACTED"));
        assertTrue(representation.contains("consumed=false"));

        assertFalse(representation.contains(TOKEN_HASH));
        assertFalse(representation.contains(FAMILY_ID.toString()));

        token.consume(CREATED_AT);

        assertTrue(token.toString().contains("consumed=true"));
        assertFalse(token.toString().contains(TOKEN_HASH));
    }
}
