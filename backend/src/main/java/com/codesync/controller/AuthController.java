package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.AuthDto;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthDto.AuthResponse>> register(@Valid @RequestBody AuthDto.RegisterRequest request) {
        AuthDto.AuthResponse response = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(response, "User registered successfully"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthDto.AuthResponse>> login(@Valid @RequestBody AuthDto.LoginRequest request) {
        AuthDto.AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Login successful"));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthDto.AuthResponse>> refresh(@RequestBody Map<String, String> body) {
        String refreshToken = body.get("refreshToken");
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Refresh token is required"));
        }
        AuthDto.AuthResponse response = authService.refresh(refreshToken);
        return ResponseEntity.ok(ApiResponse.success(response, "Token refreshed"));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthDto.UserSummary>> getCurrentUser() {
        User user = authService.getCurrentAuthenticatedUser();
        AuthDto.UserSummary summary = new AuthDto.UserSummary(
                user.getId(), user.getUsername(), user.getEmail(), user.getFullName(), user.getAvatarUrl(), user.getRole()
        );
        return ResponseEntity.ok(ApiResponse.success(summary));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPassword(
            @Valid @RequestBody AuthDto.ForgotPasswordRequest request) {
        Map<String, Object> data = authService.sendPasswordResetOtp(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success(data, "If an account exists for that email, a 6-digit OTP has been sent."));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyOtp(
            @Valid @RequestBody AuthDto.VerifyOtpRequest request) {
        Map<String, Object> data = authService.verifyPasswordResetOtp(request.getEmail(), request.getOtp());
        return ResponseEntity.ok(ApiResponse.success(data, "OTP verified successfully"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resetPassword(
            @Valid @RequestBody AuthDto.ResetPasswordRequest request) {
        Map<String, Object> data = authService.resetPasswordWithOtp(request);
        return ResponseEntity.ok(ApiResponse.success(data, "Password updated successfully. Confirmation email sent."));
    }
}
