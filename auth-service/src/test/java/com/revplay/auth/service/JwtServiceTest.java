package com.revplay.auth.service;

import com.revplay.auth.entity.Role;
import com.revplay.auth.entity.User;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    @InjectMocks
    private JwtService jwtService;

    private User testUser;
    private String testSecret;

    @BeforeEach
    void setUp() {
        // Valid BASE64-encoded secret key (64 bytes for HS512)
        testSecret = "SGVsbG9Xb3JsZFRoaXNJc0FWZXJ5TG9uZ0Jhc2U2NEVuY29kZWRTZWNyZXRLZXlGb3JIVE1BQzUxMkFsZ29yaXRobQ==";

        // Inject test values via reflection
        ReflectionTestUtils.setField(jwtService, "secret", testSecret);
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 3600000L); // 1 hour

        // Create test user
        testUser = User.builder()
                .id(1L)
                .email("test@example.com")
                .firstName("John")
                .lastName("Doe")
                .password("password123")
                .role(Role.USER)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void generateToken_shouldReturnValidJwtToken() {
        String token = jwtService.generateToken(testUser);

        assertThat(token).isNotNull().isNotEmpty();
        assertThat(token.split("\\.")).hasSize(3); // JWT format: header.payload.signature
    }

    @Test
    void validateToken_shouldReturnTrue_forValidToken() {
        String token = jwtService.generateToken(testUser);

        boolean isValid = jwtService.validateToken(token);

        assertThat(isValid).isTrue();
    }

    @Test
    void validateToken_shouldReturnFalse_forInvalidToken() {
        String invalidToken = "invalid.token.format";

        boolean isValid = jwtService.validateToken(invalidToken);

        assertThat(isValid).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalse_forExpiredToken() {
        // Set expiration to -1 to make token immediately expired
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", -1000L);
        String expiredToken = jwtService.generateToken(testUser);

        boolean isValid = jwtService.validateToken(expiredToken);

        assertThat(isValid).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalse_forNullToken() {
        boolean isValid = jwtService.validateToken(null);

        assertThat(isValid).isFalse();
    }

    @Test
    void extractUserId_shouldReturnCorrectUserId() {
        String token = jwtService.generateToken(testUser);

        Long userId = jwtService.extractUserId(token);

        assertThat(userId).isEqualTo(1L);
    }

    @Test
    void extractEmail_shouldReturnCorrectEmail() {
        String token = jwtService.generateToken(testUser);

        String email = jwtService.extractEmail(token);

        assertThat(email).isEqualTo("test@example.com");
    }

    @Test
    void extractClaim_shouldReturnRoleFromToken() {
        String token = jwtService.generateToken(testUser);

        String role = jwtService.extractClaim(token, claims -> (String) claims.get("role"));

        assertThat(role).isEqualTo("USER");
    }

    @Test
    void validateToken_shouldReturnFalse_forTamperedToken() {
        String validToken = jwtService.generateToken(testUser);
        // Tamper with signature by changing last character
        String tamperedToken = validToken.substring(0, validToken.length() - 1) + "X";

        boolean isValid = jwtService.validateToken(tamperedToken);

        assertThat(isValid).isFalse();
    }
}
