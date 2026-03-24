package com.revplay.auth.service;

import com.revplay.auth.dto.AuthResponse;
import com.revplay.auth.dto.LoginRequest;
import com.revplay.auth.dto.RegisterRequest;
import com.revplay.auth.entity.RefreshToken;
import com.revplay.auth.entity.Role;
import com.revplay.auth.entity.User;
import com.revplay.auth.exception.AuthException;
import com.revplay.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImpTest {
    private static final String EMAIL = "test@example.com";
    private static final String PASSWORD = "securePass";
    private static final String ENCODED_PASSWORD = "encodedPass";
    private static final String REFRESH_TOKEN = "refresh-token";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void register_shouldReturnAuthResponse_whenAllValid() {
        RegisterRequest request = registerRequest(EMAIL, PASSWORD);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(passwordEncoder.encode(request.getPassword())).thenReturn(ENCODED_PASSWORD);
        User savedUser = user(1L, request.getEmail(), ENCODED_PASSWORD);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(jwtService.generateToken(savedUser)).thenReturn("access-token");
        when(refreshTokenService.createRefreshToken(savedUser.getId())).thenReturn(refreshToken(savedUser.getId()));
        AuthResponse response = authService.register(request);
        assertThat(response).isNotNull();
        assertThat(response.getEmail()).isEqualTo(request.getEmail());
        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getRefreshToken()).isEqualTo(REFRESH_TOKEN);

        verify(userRepository).existsByEmail(request.getEmail());
        verify(userRepository).save(any(User.class));
        verify(jwtService).generateToken(savedUser);
        verify(refreshTokenService).createRefreshToken(savedUser.getId());
    }

    @Test
    void register_shouldThrowAuthException_whenEmailAlreadyRegistered() {
        RegisterRequest request = registerRequest("existing@example.com", PASSWORD);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(true);
        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(AuthException.class)
                .hasMessage("Email already registered");
        verify(userRepository).existsByEmail(request.getEmail());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void login_shouldReturnAuthResponse_whenCredentialsValid() {
        LoginRequest request = loginRequest(EMAIL, PASSWORD);
        User user = user(1L, request.getEmail(), ENCODED_PASSWORD);
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.getPassword(), user.getPassword())).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("access-token");
        when(refreshTokenService.createRefreshToken(user.getId())).thenReturn(refreshToken(user.getId()));
        AuthResponse response = authService.login(request);
        assertThat(response).isNotNull();
        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getRefreshToken()).isEqualTo(REFRESH_TOKEN);
        verify(userRepository).findByEmail(request.getEmail());
    }

    @Test
    void login_shouldThrowAuthException_whenInvalidPassword() {
        LoginRequest request = loginRequest(EMAIL, "wrongPass");
        User user = user(1L, request.getEmail(), ENCODED_PASSWORD);
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.getPassword(), user.getPassword())).thenReturn(false);
        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AuthException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void login_shouldThrowAuthException_whenUserNotFound() {
        LoginRequest request = loginRequest("missing@example.com", PASSWORD);
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AuthException.class)
                .hasMessage("Invalid email or password");
        verify(userRepository).findByEmail(request.getEmail());
        verify(passwordEncoder, never()).matches(any(), any());
        verify(jwtService, never()).generateToken(any(User.class));
        verify(refreshTokenService, never()).createRefreshToken(anyLong());
    }

    @Test
    void validateToken_shouldReturnTrue_whenJwtServiceReturnsTrue() {
        String token = "some-token";
        when(jwtService.validateToken(token)).thenReturn(true);

        boolean result = authService.validateToken(token);

        assertThat(result).isTrue();
        verify(jwtService).validateToken(token);
    }

    private RegisterRequest registerRequest(String email, String password) {
        RegisterRequest request = new RegisterRequest();
        request.setEmail(email);
        request.setPassword(password);
        request.setFirstName("Test");
        request.setLastName("User");
        request.setRole(Role.USER);
        return request;
    }

    private LoginRequest loginRequest(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private User user(Long id, String email, String password) {
        return User.builder().id(id).email(email).password(password).firstName("Test").lastName("User").role(Role.USER)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
    }

    private RefreshToken refreshToken(Long userId) {
        return RefreshToken.builder().id(1L).token(REFRESH_TOKEN).userId(userId).expiryDate(Instant.now().plusSeconds(3600)).build();
    }
}
