package com.codesync.service;

import com.codesync.dto.AuthDto;
import com.codesync.model.PasswordResetOtp;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.PasswordResetOtpRepository;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class AuthService {

    private static final int OTP_EXPIRY_MINUTES = 10;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final PasswordResetOtpRepository otpRepository;
    private final EmailService emailService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider,
                       PasswordResetOtpRepository otpRepository, EmailService emailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.otpRepository = otpRepository;
        this.emailService = emailService;
    }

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
        // Always assign Role.EDITOR on public registration; ignore client-supplied role
        user.setRole(Role.EDITOR);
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
        if (!tokenProvider.validateToken(refreshToken) || !tokenProvider.isRefreshToken(refreshToken)) {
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

    /** Sends a 6-digit password reset OTP email without revealing account existence. */
    public Map<String, Object> sendPasswordResetOtp(String rawEmail) {
        String normalizedEmail = normalizeEmail(rawEmail);
        Optional<User> optUser = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (optUser.isEmpty()) {
            return Map.of(
                    "email", normalizedEmail,
                    "expiresInMinutes", OTP_EXPIRY_MINUTES,
                    "message", "If an account exists for that email, a 6-digit OTP has been sent."
            );
        }
        User user = optUser.get();
        String canonicalEmail = user.getEmail().trim().toLowerCase();

        String otpCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        otpRepository.deleteByEmail(canonicalEmail);

        PasswordResetOtp record = new PasswordResetOtp(
                canonicalEmail,
                passwordEncoder.encode(otpCode),
                LocalDateTime.now().plusMinutes(OTP_EXPIRY_MINUTES)
        );
        record = otpRepository.save(record);

        try {
            emailService.sendPasswordResetOtpEmail(
                    user.getEmail(),
                    resolveDisplayName(user),
                    otpCode,
                    OTP_EXPIRY_MINUTES
            );
        } catch (RuntimeException ex) {
            otpRepository.delete(record);
            throw ex;
        }

        return Map.of(
                "email", user.getEmail(),
                "expiresInMinutes", OTP_EXPIRY_MINUTES,
                "message", "If an account exists for that email, a 6-digit OTP has been sent."
        );
    }

    /** Verifies a 6-digit password reset OTP without consuming it yet. */
    public Map<String, Object> verifyPasswordResetOtp(String rawEmail, String otpCode) {
        User user = findUserByEmail(normalizeEmail(rawEmail));
        String canonicalEmail = user.getEmail().trim().toLowerCase();
        PasswordResetOtp record = validateOtpRecord(canonicalEmail, otpCode);
        record.setVerified(true);
        otpRepository.save(record);

        return Map.of(
                "email", user.getEmail(),
                "verified", true
        );
    }

    /** Updates the user's password after validating OTP & matching confirmation, then sends timestamped email. */
    public Map<String, Object> resetPasswordWithOtp(AuthDto.ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("New password and confirm password do not match");
        }

        User user = findUserByEmail(normalizeEmail(request.getEmail()));
        String canonicalEmail = user.getEmail().trim().toLowerCase();
        PasswordResetOtp record = validateOtpRecord(canonicalEmail, request.getOtp());

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        record.setVerified(true);
        record.setUsed(true);
        otpRepository.save(record);

        LocalDateTime updatedAt = LocalDateTime.now();
        String updatedTimestamp = emailService.sendPasswordUpdatedEmail(
                user.getEmail(),
                resolveDisplayName(user),
                updatedAt,
                ZoneId.systemDefault()
        );

        return Map.of(
                "email", user.getEmail(),
                "updatedAt", updatedTimestamp
        );
    }

    private PasswordResetOtp validateOtpRecord(String canonicalEmail, String rawOtp) {
        PasswordResetOtp record = otpRepository.findTopByEmailOrderByCreatedAtDesc(canonicalEmail)
                .orElseThrow(() -> new IllegalArgumentException("No active OTP found. Please request a new code."));

        if (record.isUsed()) {
            throw new IllegalArgumentException("This OTP has already been used. Please request a new code.");
        }
        if (record.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("This OTP has expired. Please request a new code.");
        }
        if (record.getAttempts() >= MAX_OTP_ATTEMPTS) {
            throw new IllegalArgumentException("Too many invalid OTP attempts. Please request a new code.");
        }

        String sanitizedOtp = rawOtp != null ? rawOtp.trim() : "";
        if (!passwordEncoder.matches(sanitizedOtp, record.getOtpHash())) {
            record.setAttempts(record.getAttempts() + 1);
            otpRepository.save(record);
            int remaining = Math.max(0, MAX_OTP_ATTEMPTS - record.getAttempts());
            throw new IllegalArgumentException(remaining > 0
                    ? "Invalid OTP code. " + remaining + " attempt(s) remaining."
                    : "Too many invalid OTP attempts. Please request a new code.");
        }
        return record;
    }

    private User findUserByEmail(String normalizedEmail) {
        return userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new NoSuchElementException("No CodeSync account found with email: " + normalizedEmail));
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        return rawEmail.trim().toLowerCase();
    }

    private String resolveDisplayName(User user) {
        return (user.getFullName() != null && !user.getFullName().isBlank())
                ? user.getFullName()
                : user.getUsername();
    }
}
