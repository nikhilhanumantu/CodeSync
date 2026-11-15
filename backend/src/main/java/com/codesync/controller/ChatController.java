package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.model.ChatMessage;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.ChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final AuthService authService;

    public ChatController(ChatService chatService, AuthService authService) {
        this.chatService = chatService;
        this.authService = authService;
    }

    @GetMapping("/room/{roomCode}")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> getMessages(@PathVariable String roomCode) {
        List<ChatMessage> list = chatService.getRecentMessages(roomCode);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @PostMapping("/room/{roomCode}")
    public ResponseEntity<ApiResponse<ChatMessage>> postMessage(
            @PathVariable String roomCode, @RequestBody Map<String, String> body) {
        User user = authService.getCurrentAuthenticatedUser();
        String message = body.getOrDefault("message", "");
        String messageType = body.getOrDefault("messageType", "TEXT");
        String codeSnippet = body.get("codeSnippet");

        ChatMessage saved = chatService.postMessage(roomCode, user, message, messageType, codeSnippet);
        return ResponseEntity.ok(ApiResponse.success(saved));
    }
}
