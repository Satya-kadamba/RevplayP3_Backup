package com.revplay.auth.service;

import com.revplay.auth.entity.RefreshToken;
import com.revplay.auth.exception.AuthException;
import com.revplay.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @InjectMocks
    private RefreshTokenService refreshTokenService;

    @Test
    void createRefreshToken_shouldSaveToken() {
        ReflectionTestUtils.setField(refreshTokenService, "refreshTokenDurationMs", 60000L);
        when(refreshTokenRepository.save(org.mockito.ArgumentMatchers.any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RefreshToken token = refreshTokenService.createRefreshToken(1L);

        assertThat(token.getUserId()).isEqualTo(1L);
        assertThat(token.getToken()).isNotBlank();
        assertThat(token.getExpiryDate()).isAfter(Instant.now());
        verify(refreshTokenRepository).save(org.mockito.ArgumentMatchers.any(RefreshToken.class));
    }

    @Test
    void findByToken_shouldReturnToken() {
        RefreshToken token = token("abc", Instant.now().plusSeconds(60));
        when(refreshTokenRepository.findByToken("abc")).thenReturn(Optional.of(token));

        assertThat(refreshTokenService.findByToken("abc")).contains(token);
    }

    @Test
    void verifyExpiration_shouldReturnToken_whenNotExpired() {
        RefreshToken token = token("abc", Instant.now().plusSeconds(60));

        assertThat(refreshTokenService.verifyExpiration(token)).isEqualTo(token);
        verify(refreshTokenRepository, never()).delete(token);
    }

    @Test
    void verifyExpiration_shouldThrowException_whenExpired() {
        RefreshToken token = token("abc", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> refreshTokenService.verifyExpiration(token))
                .isInstanceOf(AuthException.class)
                .hasMessage("Refresh token was expired. Please make a new login request");

        verify(refreshTokenRepository).delete(token);
    }

    @Test
    void deleteByUserId_shouldCallRepository() {
        refreshTokenService.deleteByUserId(1L);
        verify(refreshTokenRepository).deleteByUserId(1L);
    }

    private RefreshToken token(String value, Instant expiry) {
        return RefreshToken.builder().token(value).userId(1L).expiryDate(expiry).build();
    }
}
