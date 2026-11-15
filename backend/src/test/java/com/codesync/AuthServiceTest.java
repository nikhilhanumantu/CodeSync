package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("h2")
@Transactional
public class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Test
    public void testUserRegistrationAndLogin() {
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername("testuser1");
        req.setEmail("testuser1@example.com");
        req.setPassword("SecretPass123!");
        req.setFullName("Test User One");
        req.setRole(Role.EDITOR);

        AuthDto.AuthResponse regResp = authService.register(req);
        assertNotNull(regResp);
        assertNotNull(regResp.getToken());
        assertEquals("testuser1", regResp.getUser().getUsername());

        // Test duplicate username
        assertThrows(IllegalArgumentException.class, () -> authService.register(req));

        // Test login
        AuthDto.LoginRequest loginReq = new AuthDto.LoginRequest();
        loginReq.setUsernameOrEmail("testuser1");
        loginReq.setPassword("SecretPass123!");

        AuthDto.AuthResponse loginResp = authService.login(loginReq);
        assertNotNull(loginResp);
        assertNotNull(loginResp.getToken());
        assertEquals("testuser1", loginResp.getUser().getUsername());
    }
}
