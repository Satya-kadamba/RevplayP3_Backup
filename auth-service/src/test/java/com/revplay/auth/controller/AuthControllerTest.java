package com.revplay.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.revplay.auth.dto.AuthResponse;
import com.revplay.auth.dto.LoginRequest;
import com.revplay.auth.dto.RegisterRequest;
import com.revplay.auth.dto.TokenRefreshRequest;
import com.revplay.auth.entity.RefreshToken;
import com.revplay.auth.entity.Role;
import com.revplay.auth.entity.User;
import com.revplay.auth.repository.UserRepository;
import com.revplay.auth.service.AuthService;
import com.revplay.auth.service.JwtService;
import com.revplay.auth.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(com.revplay.auth.config.SecurityConfig.class)
class AuthControllerTest {
    private static final String EMAIL = "test@example.com";
    private static final String PASSWORD = "securePass";
    private static final String REFRESH_TOKEN = "refresh-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthService authService;

    @MockBean
    private RefreshTokenService refreshTokenService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private UserRepository userRepository;

    @Test
    void register_shouldReturnCreatedResponse() throws Exception {
        RegisterRequest request = registerRequest(EMAIL, PASSWORD, "Test", "User", Role.USER);
        AuthResponse response = authResponse(1L, "access-token", REFRESH_TOKEN);
        when(authService.register(any(RegisterRequest.class))).thenReturn(response);
        postJson("/api/auth/register", request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value(REFRESH_TOKEN))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void register_shouldReturnBadRequest_whenValidationFails() throws Exception {
        RegisterRequest request = registerRequest("invalid-email", "123", "", "", null);

        postJson("/api/auth/register", request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.validationErrors.email").value("Email should be valid"))
                .andExpect(jsonPath("$.validationErrors.password").value("Password must be at least 6 characters"))
                .andExpect(jsonPath("$.validationErrors.firstName").value("First name is required"))
                .andExpect(jsonPath("$.validationErrors.lastName").value("Last name is required"))
                .andExpect(jsonPath("$.validationErrors.role").value("Role is required"));

        verify(authService, never()).register(any(RegisterRequest.class));
    }

    @Test
    void login_shouldReturnOkResponse() throws Exception {
        LoginRequest request = loginRequest(EMAIL, PASSWORD);
        AuthResponse response = authResponse(1L, "access-token", REFRESH_TOKEN);
        when(authService.login(any(LoginRequest.class))).thenReturn(response);
        postJson("/api/auth/login", request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value(REFRESH_TOKEN))
                .andExpect(jsonPath("$.userId").value(1));
    }

    @Test
    void refreshToken_shouldReturnNewAccessToken() throws Exception {
        TokenRefreshRequest request = refreshRequest(REFRESH_TOKEN);
        RefreshToken refreshToken = refreshToken(1L, 1L, REFRESH_TOKEN);
        User user = user(1L, EMAIL, "encoded");

        when(refreshTokenService.findByToken(REFRESH_TOKEN)).thenReturn(Optional.of(refreshToken));
        when(refreshTokenService.verifyExpiration(refreshToken)).thenReturn(refreshToken);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("new-access-token");

        postJson("/api/auth/refresh", request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access-token"))
                .andExpect(jsonPath("$.refreshToken").value(REFRESH_TOKEN))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void logout_shouldDeleteRefreshTokenAndReturnMessage() throws Exception {
        TokenRefreshRequest request = refreshRequest(REFRESH_TOKEN);
        RefreshToken refreshToken = refreshToken(1L, 42L, REFRESH_TOKEN);

        when(refreshTokenService.findByToken(REFRESH_TOKEN)).thenReturn(Optional.of(refreshToken));

        postJson("/api/auth/logout", request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logout successful"));

        verify(refreshTokenService).deleteByUserId(42L);
    }

    @Test
    void validateToken_shouldReturnUserDetails_whenTokenIsValid() throws Exception {
        when(authService.validateToken("valid-token")).thenReturn(true);
        when(jwtService.extractUserId("valid-token")).thenReturn(7L);
        when(jwtService.extractEmail("valid-token")).thenReturn(EMAIL);

        mockMvc.perform(get("/api/auth/validate").param("token", "valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.userId").value(7))
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @Test
    void validateToken_shouldReturnOnlyValidity_whenTokenIsInvalid() throws Exception {
        when(authService.validateToken("invalid-token")).thenReturn(false);

        mockMvc.perform(get("/api/auth/validate").param("token", "invalid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());

        verify(jwtService, never()).extractUserId("invalid-token");
        verify(jwtService, never()).extractEmail("invalid-token");
    }

    private ResultActions postJson(String url, Object body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)));
    }

    private RegisterRequest registerRequest(String email, String password, String firstName, String lastName, Role role) {
        return RegisterRequest.builder().email(email).password(password).firstName(firstName).lastName(lastName).role(role).build();
    }

    private LoginRequest loginRequest(String email, String password) { return LoginRequest.builder().email(email).password(password).build(); }

    private TokenRefreshRequest refreshRequest(String token) { return TokenRefreshRequest.builder().refreshToken(token).build(); }

    private AuthResponse authResponse(Long userId, String accessToken, String refreshToken) {
        return AuthResponse.builder().accessToken(accessToken).refreshToken(refreshToken).userId(userId)
                .email(EMAIL).firstName("Test").lastName("User").role(Role.USER).build();
    }

    private RefreshToken refreshToken(Long id, Long userId, String token) {
        return RefreshToken.builder().id(id).token(token).userId(userId).expiryDate(Instant.now().plusSeconds(3600)).build();
    }

    private User user(Long id, String email, String password) {
        return User.builder().id(id).email(email).password(password).firstName("Test").lastName("User").role(Role.USER)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
    }
}
