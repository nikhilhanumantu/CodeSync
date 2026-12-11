package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.DirectChatDto;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.DirectChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/direct-chat")
public class DirectChatController {

    private final DirectChatService directChatService;
    private final AuthService authService;

    public DirectChatController(DirectChatService directChatService, AuthService authService) {
        this.directChatService = directChatService;
        this.authService = authService;
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<DirectChatDto.ChatUserSummary>>> searchUsers(
            @RequestParam(name = "query", required = false, defaultValue = "") String query) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(ApiResponse.success(directChatService.searchUsersByUsername(query, currentUser)));
    }

    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<List<DirectChatDto.ConversationSummary>>> getConversations() {
        User currentUser = authService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(ApiResponse.success(directChatService.getConversations(currentUser)));
    }

    @GetMapping("/messages/{peerUsername}")
    public ResponseEntity<ApiResponse<DirectChatDto.ConversationThreadResponse>> getConversationByUsername(
            @PathVariable String peerUsername) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(ApiResponse.success(
                directChatService.getConversationMessages(null, peerUsername, currentUser)));
    }

    @PostMapping("/messages")
    public ResponseEntity<ApiResponse<DirectChatDto.DirectMessageResponse>> sendMessage(
            @Valid @RequestBody DirectChatDto.SendMessageRequest request) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(ApiResponse.success(
                directChatService.sendMessage(request, currentUser), "Message sent"));
    }

    @PostMapping("/messages/{peerId}/read")
    public ResponseEntity<ApiResponse<Map<String, Long>>> markConversationRead(@PathVariable Long peerId) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        long markedCount = directChatService.markConversationAsRead(peerId, currentUser);
        return ResponseEntity.ok(ApiResponse.success(Map.of("markedRead", markedCount)));
    }
}
