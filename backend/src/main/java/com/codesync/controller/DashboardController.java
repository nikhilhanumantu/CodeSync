package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final AuthService authService;

    public DashboardController(DashboardService dashboardService, AuthService authService) {
        this.dashboardService = dashboardService;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard() {
        User user = authService.getCurrentAuthenticatedUser();
        Map<String, Object> data = dashboardService.getDashboardData(user);
        return ResponseEntity.ok(ApiResponse.success(data));
    }
}
