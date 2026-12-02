package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.shared.security.jwt.JwtProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefreshTokenIssuanceServiceTest {

    private static final String RAW_TOKEN = "A".repeat(43);

    private static final String TOKEN_HASH = "a".repeat(64);

    private RefreshTokenGenerator generator;

    private RefreshTokenFamilyRepository familyRepository;

    private RefreshTokenRepository tokenRepository;

    private RefreshTokenIssuanceService service;

    private GeneratedRefreshToken generated;

    private User user;

    @BeforeEach
    void setUp() {

        generator = mock(RefreshTokenGenerator.class);

        familyRepository = mock(RefreshTokenFamilyRepository.class);

        tokenRepository = mock(RefreshTokenRepository.class);

        generated = new GeneratedRefreshToken(
                RAW_TOKEN,
                TOKEN_HASH
        );

        user = new User(
                "Refresh Token User",
                "refresh@example.com",
                "test-password-hash",
                UserRole.ADMIN
        );

        user.activate();

        JwtProperties properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        service = new RefreshTokenIssuanceService(
                generator,
                familyRepository,
                tokenRepository,
                properties
        );

        when(generator.generate()).thenReturn(generated);

        when(familyRepository.save(any(RefreshTokenFamily.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(tokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldRejectMissingUser() {

        assertThrows(
                NullPointerException.class,
                () -> service.issue(null)
        );

        verifyNoInteractions(
                generator,
                familyRepository,
                tokenRepository
        );
    }

    @Test
    void shouldRejectIneligibleUser() {

        User inactive = new User(
                "Inactive User",
                "inactive@example.com",
                "test-password-hash",
                UserRole.ADMIN
        );

        assertThrows(
                IllegalStateException.class,
                () -> service.issue(inactive)
        );

        verifyNoInteractions(
                generator,
                familyRepository,
                tokenRepository
        );
    }

    @Test
    void shouldReturnGeneratedRawRefreshToken() {

        IssuedRefreshToken result = service.issue(user);

        assertNotNull(result.expiresAt());

        assertEquals(RAW_TOKEN, result.rawToken());
        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshToken.class
        );

        verify(tokenRepository).save(captor.capture());

        assertEquals(
                captor.getValue().getExpiresAt(),
                result.expiresAt()
        );

        assertFalse(result.toString().contains(RAW_TOKEN));
    }

    @Test
    void shouldPersistFamilyForAuthenticatedUser() {

        service.issue(user);

        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenFamily.class
        );

        verify(familyRepository).save(captor.capture());

        RefreshTokenFamily family = captor.getValue();

        assertEquals(user.getId(), family.getUserId());

        assertNotNull(family.getCreatedAt());

        assertEquals(
                Duration.ofDays(7),
                Duration.between(
                        family.getCreatedAt(),
                        family.getExpiresAt()
                )
        );
    }

    @Test
    void shouldPersistOnlyTokenHash() {

        service.issue(user);

        var familyCaptor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenFamily.class
        );

        var tokenCaptor = org.mockito.ArgumentCaptor.forClass(
                RefreshToken.class
        );

        verify(familyRepository).save(familyCaptor.capture());

        verify(tokenRepository).save(tokenCaptor.capture());

        RefreshTokenFamily family = familyCaptor.getValue();

        RefreshToken token = tokenCaptor.getValue();

        assertEquals(family.getId(), token.getFamilyId());

        assertEquals(TOKEN_HASH, token.getTokenHash());

        assertNotEquals(RAW_TOKEN, token.getTokenHash());

        assertEquals(family.getCreatedAt(), token.getCreatedAt());

        assertEquals(family.getExpiresAt(), token.getExpiresAt());
    }

    @Test
    void shouldPersistFamilyBeforeRefreshToken() {

        service.issue(user);

        var order = inOrder(
                generator,
                familyRepository,
                tokenRepository
        );

        order.verify(generator).generate();

        order.verify(familyRepository)
                .save(any(RefreshTokenFamily.class));

        order.verify(tokenRepository)
                .save(any(RefreshToken.class));

        order.verifyNoMoreInteractions();
    }

    @Test
    void shouldNotPersistTokenWhenFamilyPersistenceFails() {

        when(familyRepository.save(any(RefreshTokenFamily.class)))
                .thenThrow(new IllegalStateException("Family persistence failed"));

        assertThrows(
                IllegalStateException.class,
                () -> service.issue(user)
        );

        verify(tokenRepository, never()).save(any());
    }

    @Test
    void shouldPropagateTokenPersistenceFailure() {

        when(tokenRepository.save(any(RefreshToken.class)))
                .thenThrow(new IllegalStateException("Token persistence failed"));

        assertThrows(
                IllegalStateException.class,
                () -> service.issue(user)
        );

        verify(familyRepository).save(any(RefreshTokenFamily.class));

        verify(tokenRepository).save(any(RefreshToken.class));
    }
}
