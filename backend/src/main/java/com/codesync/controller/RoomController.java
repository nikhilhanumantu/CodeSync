package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.RoomDto;
import com.codesync.model.CodingRoom;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.ProjectService;
import com.codesync.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;
    private final AuthService authService;
    private final ProjectService projectService;

    public RoomController(RoomService roomService, AuthService authService, ProjectService projectService) {
        this.roomService = roomService;
        this.authService = authService;
        this.projectService = projectService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<RoomDto.RoomResponse>>> listRooms() {
        User user = authService.getCurrentAuthenticatedUser();
        List<CodingRoom> rooms = roomService.getAccessibleRooms(user);
        List<RoomDto.RoomResponse> response = roomService.toResponseList(rooms, user);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/project/{projectId}/ensure")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> ensureProjectRoom(@PathVariable Long projectId) {
        User user = authService.getCurrentAuthenticatedUser();
        CodingRoom room = roomService.ensureDefaultRoomForProject(projectId, user);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room, user)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> createRoom(@Valid @RequestBody RoomDto.CreateRoomRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        CodingRoom room = roomService.createRoom(request, user);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room, user), "Coding room created successfully"));
    }

    @GetMapping("/{code}")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> getRoom(@PathVariable String code) {
        User user = authService.getCurrentAuthenticatedUser();
        CodingRoom room = roomService.getRoomByCode(code);
        projectService.checkPermission(room.getProject(), user, Role.VIEWER);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room, user)));
    }

    @GetMapping("/invite/{token}")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> getRoomByInviteToken(@PathVariable String token) {
        CodingRoom room = roomService.getRoomByInviteToken(token);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room)));
    }

    @PostMapping("/invite/{token}/join")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> joinRoomByInviteToken(@PathVariable String token) {
        User user = authService.getCurrentAuthenticatedUser();
        CodingRoom room = roomService.joinByInviteToken(token, user);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room), "Joined room successfully via invitation"));
    }

    @PostMapping("/{code}/join")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> joinRoom(@PathVariable String code) {
        User user = authService.getCurrentAuthenticatedUser();
        roomService.joinRoom(code, user);
        CodingRoom room = roomService.getRoomByCode(code);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room, user), "Joined room successfully"));
    }

    @PostMapping("/{code}/revoke-invite")
    public ResponseEntity<ApiResponse<RoomDto.RoomResponse>> revokeInviteToken(@PathVariable String code) {
        User user = authService.getCurrentAuthenticatedUser();
        CodingRoom room = roomService.revokeInviteToken(code, user);
        return ResponseEntity.ok(ApiResponse.success(roomService.toResponse(room), "Invite token regenerated"));
    }

    @PutMapping("/{code}/members/{userId}/role")
    public ResponseEntity<ApiResponse<Void>> updateMemberRole(
            @PathVariable String code, @PathVariable Long userId, @RequestBody Map<String, String> body) {
        User user = authService.getCurrentAuthenticatedUser();
        String roleStr = body.getOrDefault("role", "EDITOR");
        Role role = Role.valueOf(roleStr.toUpperCase());
        roomService.updateMemberRole(code, userId, role, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Member role updated successfully"));
    }

    @PostMapping("/{code}/leave")
    public ResponseEntity<ApiResponse<Void>> leaveRoom(@PathVariable String code) {
        User user = authService.getCurrentAuthenticatedUser();
        roomService.leaveRoom(code, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Left room successfully"));
    }

    @PostMapping("/{code}/cursor")
    public ResponseEntity<ApiResponse<Void>> updateCursor(
            @PathVariable String code, @RequestBody Map<String, Integer> cursorData) {
        User user = authService.getCurrentAuthenticatedUser();
        int line = cursorData.getOrDefault("line", 1);
        int col = cursorData.getOrDefault("col", 1);
        roomService.updateCursor(code, user, line, col);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
