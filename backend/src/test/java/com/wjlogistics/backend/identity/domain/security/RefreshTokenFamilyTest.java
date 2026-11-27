package com.wjlogistics.backend.identity.domain.security;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenFamilyTest {

    private static final UUID USER_ID =
            UUID.fromString("12345678-1234-1234-1234-123456789012");

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T12:00:00Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plusSeconds(604800);

    private RefreshTokenFamily createFamily() {

        return new RefreshTokenFamily(
                USER_ID,
                CREATED_AT,
                EXPIRES_AT
        );
    }

    @Test
    void shouldCreateValidFamily() {

        RefreshTokenFamily family = createFamily();

        assertAll(
                () -> assertNotNull(family.getId()),
                () -> assertEquals(USER_ID, family.getUserId()),
                () -> assertEquals(CREATED_AT, family.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, family.getExpiresAt()),
                () -> assertNull(family.getRevokedAt()),
                () -> assertNull(family.getRevocationReason()),
                () -> assertFalse(family.isRevoked()),
                () -> assertTrue(family.isActive(CREATED_AT))
        );
    }

    @Test
    void shouldGenerateUniqueFamilyIds() {

        assertNotEquals(
                createFamily().getId(),
                createFamily().getId()
        );
    }

    @Test
    void shouldRejectNullUserId() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenFamily(
                        null,
                        CREATED_AT,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectNullCreationTimestamp() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenFamily(
                        USER_ID,
                        null,
                        EXPIRES_AT
                )
        );
    }

    @Test
    void shouldRejectNullExpirationTimestamp() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenFamily(
                        USER_ID,
                        CREATED_AT,
                        null
                )
        );
    }

    @Test
    void shouldRejectExpirationEqualToCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshTokenFamily(
                        USER_ID,
                        CREATED_AT,
                        CREATED_AT
                )
        );
    }

    @Test
    void shouldRejectExpirationBeforeCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshTokenFamily(
                        USER_ID,
                        CREATED_AT,
                        CREATED_AT.minusSeconds(1)
                )
        );
    }

    @Test
    void shouldBeActiveAtCreation() {

        assertTrue(createFamily().isActive(CREATED_AT));
    }

    @Test
    void shouldNotBeActiveBeforeCreation() {

        assertFalse(
                createFamily().isActive(CREATED_AT.minusNanos(1))
        );
    }

    @Test
    void shouldBeActiveImmediatelyBeforeExpiration() {

        RefreshTokenFamily family = createFamily();

        Instant now = EXPIRES_AT.minusNanos(1);

        assertTrue(family.isActive(now));
        assertFalse(family.isExpired(now));
    }

    @Test
    void shouldExpireExactlyAtExpirationTimestamp() {

        RefreshTokenFamily family = createFamily();

        assertTrue(family.isExpired(EXPIRES_AT));
        assertFalse(family.isActive(EXPIRES_AT));
    }

    @Test
    void shouldRemainExpiredAfterExpirationTimestamp() {

        RefreshTokenFamily family = createFamily();

        Instant now = EXPIRES_AT.plusSeconds(1);

        assertTrue(family.isExpired(now));
        assertFalse(family.isActive(now));
    }

    @Test
    void shouldNotBeRevokedMerelyBecauseItExpired() {

        RefreshTokenFamily family = createFamily();

        assertTrue(family.isExpired(EXPIRES_AT));
        assertFalse(family.isRevoked());
        assertNull(family.getRevokedAt());
        assertNull(family.getRevocationReason());
    }

    @Test
    void shouldRevokeActiveFamily() {

        RefreshTokenFamily family = createFamily();

        Instant revokedAt = CREATED_AT.plusSeconds(60);

        family.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                revokedAt
        );

        assertAll(
                () -> assertTrue(family.isRevoked()),
                () -> assertFalse(family.isActive(revokedAt)),
                () -> assertEquals(revokedAt, family.getRevokedAt()),
                () -> assertEquals(
                        RefreshTokenRevocationReason.LOGOUT,
                        family.getRevocationReason()
                ),
                () -> assertEquals(EXPIRES_AT, family.getExpiresAt())
        );
    }

    @Test
    void shouldPreserveOriginalRevocation() {

        RefreshTokenFamily family = createFamily();

        Instant firstRevocation = CREATED_AT.plusSeconds(60);

        family.revoke(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                firstRevocation
        );

        family.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                firstRevocation.plusSeconds(60)
        );

        assertEquals(firstRevocation, family.getRevokedAt());

        assertEquals(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                family.getRevocationReason()
        );
    }

    @Test
    void shouldAllowRevocationAfterExpiration() {

        RefreshTokenFamily family = createFamily();

        Instant revokedAt = EXPIRES_AT.plusSeconds(1);

        family.revoke(
                RefreshTokenRevocationReason.PASSWORD_CHANGED,
                revokedAt
        );

        assertTrue(family.isRevoked());
        assertTrue(family.isExpired(revokedAt));
        assertFalse(family.isActive(revokedAt));
        assertEquals(revokedAt, family.getRevokedAt());
    }

    @Test
    void shouldRejectNullRevocationReason() {

        RefreshTokenFamily family = createFamily();

        assertThrows(
                NullPointerException.class,
                () -> family.revoke(null, CREATED_AT)
        );

        assertFalse(family.isRevoked());
    }

    @Test
    void shouldRejectNullRevocationTimestamp() {

        RefreshTokenFamily family = createFamily();

        assertThrows(
                NullPointerException.class,
                () -> family.revoke(
                        RefreshTokenRevocationReason.LOGOUT,
                        null
                )
        );

        assertFalse(family.isRevoked());
    }

    @Test
    void shouldRejectRevocationBeforeCreation() {

        RefreshTokenFamily family = createFamily();

        assertThrows(
                IllegalArgumentException.class,
                () -> family.revoke(
                        RefreshTokenRevocationReason.LOGOUT,
                        CREATED_AT.minusNanos(1)
                )
        );

        assertFalse(family.isRevoked());
    }

    @Test
    void shouldRestoreActiveFamily() {

        UUID id = UUID.randomUUID();

        RefreshTokenFamily family = RefreshTokenFamily.restore(
                id,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );

        assertAll(
                () -> assertEquals(id, family.getId()),
                () -> assertEquals(USER_ID, family.getUserId()),
                () -> assertEquals(CREATED_AT, family.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, family.getExpiresAt()),
                () -> assertNull(family.getRevokedAt()),
                () -> assertNull(family.getRevocationReason()),
                () -> assertTrue(family.isActive(CREATED_AT))
        );
    }

    @Test
    void shouldRestoreRevokedFamily() {

        UUID id = UUID.randomUUID();

        Instant revokedAt = CREATED_AT.plusSeconds(120);

        RefreshTokenFamily family = RefreshTokenFamily.restore(
                id,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                revokedAt,
                RefreshTokenRevocationReason.TOKEN_REUSE
        );

        assertAll(
                () -> assertEquals(id, family.getId()),
                () -> assertEquals(USER_ID, family.getUserId()),
                () -> assertEquals(CREATED_AT, family.getCreatedAt()),
                () -> assertEquals(EXPIRES_AT, family.getExpiresAt()),
                () -> assertEquals(revokedAt, family.getRevokedAt()),
                () -> assertEquals(
                        RefreshTokenRevocationReason.TOKEN_REUSE,
                        family.getRevocationReason()
                ),
                () -> assertTrue(family.isRevoked()),
                () -> assertFalse(family.isActive(revokedAt))
        );
    }

    @Test
    void shouldRejectRestorationWithoutId() {

        assertThrows(
                NullPointerException.class,
                () -> RefreshTokenFamily.restore(
                        null,
                        USER_ID,
                        CREATED_AT,
                        EXPIRES_AT,
                        null,
                        null
                )
        );
    }

    @Test
    void shouldRejectRestorationWithRevocationTimestampOnly() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamily.restore(
                        UUID.randomUUID(),
                        USER_ID,
                        CREATED_AT,
                        EXPIRES_AT,
                        CREATED_AT,
                        null
                )
        );
    }

    @Test
    void shouldRejectRestorationWithRevocationReasonOnly() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamily.restore(
                        UUID.randomUUID(),
                        USER_ID,
                        CREATED_AT,
                        EXPIRES_AT,
                        null,
                        RefreshTokenRevocationReason.LOGOUT
                )
        );
    }

    @Test
    void shouldRejectRestorationWithRevocationBeforeCreation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RefreshTokenFamily.restore(
                        UUID.randomUUID(),
                        USER_ID,
                        CREATED_AT,
                        EXPIRES_AT,
                        CREATED_AT.minusNanos(1),
                        RefreshTokenRevocationReason.LOGOUT
                )
        );
    }

    @Test
    void shouldRejectNullTimestampWhenCheckingExpiration() {

        RefreshTokenFamily family = createFamily();

        assertThrows(
                NullPointerException.class,
                () -> family.isExpired(null)
        );
    }

    @Test
    void shouldRejectNullTimestampWhenCheckingActivity() {

        RefreshTokenFamily family = createFamily();

        assertThrows(
                NullPointerException.class,
                () -> family.isActive(null)
        );
    }

    @Test
    void shouldProvideMinimalStringRepresentation() {

        RefreshTokenFamily family = createFamily();

        String representation = family.toString();

        assertTrue(representation.contains(family.getId().toString()));
        assertTrue(representation.contains("revoked=false"));
        assertFalse(representation.contains(USER_ID.toString()));

        family.revoke(
                RefreshTokenRevocationReason.SECURITY_EVENT,
                CREATED_AT
        );

        assertTrue(family.toString().contains("revoked=true"));
    }
}
