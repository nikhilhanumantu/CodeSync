package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
    }

    @Transactional
    public AuthDto.AuthResponse register(AuthDto.RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("Username is already taken");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email is already registered");
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setFullName(request.getFullName());
        user.setRole(request.getRole() != null ? request.getRole() : Role.EDITOR);
        user.setAvatarUrl("assets/default-avatar.svg");

        user = userRepository.save(user);

        String token = tokenProvider.generateTokenFromUsername(user.getUsername(), user.getId(), user.getEmail());
        String refreshToken = tokenProvider.generateRefreshToken(user.getUsername());

        AuthDto.UserSummary summary = new AuthDto.UserSummary(
                user.getId(), user.getUsername(), user.getEmail(), user.getFullName(), resolveAvatar(user.getAvatarUrl()), user.getRole()
        );

        return new AuthDto.AuthResponse(token, refreshToken, tokenProvider.getExpirationInMs(), summary);
    }

    private String resolveAvatar(String url) {
        if (url == null || url.isBlank() || url.contains("dicebear") || url.contains("googleusercontent")) {
            return "assets/default-avatar.svg";
        }
        return url;
    }

    public AuthDto.AuthResponse login(AuthDto.LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsernameOrEmail(), request.getPassword())
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        User user = userRepository.findByUsername(request.getUsernameOrEmail())
                .or(() -> userRepository.findByEmail(request.getUsernameOrEmail()))
                .orElseThrow(() -> new IllegalArgumentException("Invalid user credentials"));

        String token = tokenProvider.generateToken(authentication);
        String refreshToken = tokenProvider.generateRefreshToken(user.getUsername());

        AuthDto.UserSummary summary = new AuthDto.UserSummary(
                user.getId(), user.getUsername(), user.getEmail(), user.getFullName(), resolveAvatar(user.getAvatarUrl()), user.getRole()
        );

        return new AuthDto.AuthResponse(token, refreshToken, tokenProvider.getExpirationInMs(), summary);
    }

    public AuthDto.AuthResponse refresh(String refreshToken) {
        if (!tokenProvider.validateToken(refreshToken)) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }
        String username = tokenProvider.getUsernameFromJwt(refreshToken);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String newToken = tokenProvider.generateTokenFromUsername(user.getUsername(), user.getId(), user.getEmail());
        String newRefreshToken = tokenProvider.generateRefreshToken(user.getUsername());

        AuthDto.UserSummary summary = new AuthDto.UserSummary(
                user.getId(), user.getUsername(), user.getEmail(), user.getFullName(), resolveAvatar(user.getAvatarUrl()), user.getRole()
        );

        return new AuthDto.AuthResponse(newToken, newRefreshToken, tokenProvider.getExpirationInMs(), summary);
    }

    public User getCurrentAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new IllegalStateException("No authenticated user in context");
        }
        return userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found in database"));
    }
}
