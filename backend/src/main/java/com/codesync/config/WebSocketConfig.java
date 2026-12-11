package com.codesync.config;

import com.codesync.websocket.CollaborationWebSocketHandler;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final CollaborationWebSocketHandler collaborationWebSocketHandler;
    private final DirectChatWebSocketHandler directChatWebSocketHandler;

    public WebSocketConfig(CollaborationWebSocketHandler collaborationWebSocketHandler,
                           DirectChatWebSocketHandler directChatWebSocketHandler) {
        this.collaborationWebSocketHandler = collaborationWebSocketHandler;
        this.directChatWebSocketHandler = directChatWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(collaborationWebSocketHandler, "/ws/collaboration")
                .setAllowedOrigins("*");
        registry.addHandler(directChatWebSocketHandler, "/ws/direct-chat")
                .setAllowedOrigins("*");
    }
}
