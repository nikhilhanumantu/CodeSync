package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import com.codesync.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Test
    public void testUserRegistrationAndLogin() {
        String uname = "testuser_" + System.currentTimeMillis();
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername(uname);
        req.setEmail(uname + "@example.com");
        req.setPassword("SecretPass123!");
        req.setFullName("Test User One");
        req.setRole(Role.ADMIN); // Attempt privilege escalation

        try {
            AuthDto.AuthResponse regResp = authService.register(req);
            assertNotNull(regResp);
            assertNotNull(regResp.getToken());
            assertEquals(uname, regResp.getUser().getUsername());
            assertEquals(Role.EDITOR, regResp.getUser().getRole());

            User saved = userRepository.findByUsername(uname).orElseThrow();
            assertEquals(Role.EDITOR, saved.getRole());

            // Token type separation checks
            assertTrue(tokenProvider.isAccessToken(regResp.getToken()));
            assertFalse(tokenProvider.isRefreshToken(regResp.getToken()));
            assertTrue(tokenProvider.isRefreshToken(regResp.getRefreshToken()));
            assertFalse(tokenProvider.isAccessToken(regResp.getRefreshToken()));

            // Using access token to refresh must fail
            assertThrows(IllegalArgumentException.class, () -> authService.refresh(regResp.getToken()));

            // Refresh token succeeds on refresh endpoint
            AuthDto.AuthResponse refreshed = authService.refresh(regResp.getRefreshToken());
            assertNotNull(refreshed.getToken());
            assertTrue(tokenProvider.isAccessToken(refreshed.getToken()));

            // Test duplicate username
            assertThrows(IllegalArgumentException.class, () -> authService.register(req));

            // Test login
            AuthDto.LoginRequest loginReq = new AuthDto.LoginRequest();
            loginReq.setUsernameOrEmail(uname);
            loginReq.setPassword("SecretPass123!");

            AuthDto.AuthResponse loginResp = authService.login(loginReq);
            assertNotNull(loginResp);
            assertNotNull(loginResp.getToken());
            assertEquals(uname, loginResp.getUser().getUsername());
        } finally {
            userRepository.findByUsername(uname).ifPresent(userRepository::delete);
        }
    }
}
