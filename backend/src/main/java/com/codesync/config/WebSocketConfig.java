package com.codesync.config;

import com.codesync.websocket.CollaborationWebSocketHandler;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final CollaborationWebSocketHandler collaborationWebSocketHandler;
    private final DirectChatWebSocketHandler directChatWebSocketHandler;
    private final Environment environment;

    public WebSocketConfig(CollaborationWebSocketHandler collaborationWebSocketHandler,
                           DirectChatWebSocketHandler directChatWebSocketHandler,
                           Environment environment) {
        this.collaborationWebSocketHandler = collaborationWebSocketHandler;
        this.directChatWebSocketHandler = directChatWebSocketHandler;
        this.environment = environment;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        String[] allowedPatterns = SecurityConfig.resolveAllowedOriginPatterns(environment)
                .toArray(new String[0]);
        registry.addHandler(collaborationWebSocketHandler, "/ws/collaboration")
                .setAllowedOriginPatterns(allowedPatterns);
        registry.addHandler(directChatWebSocketHandler, "/ws/direct-chat")
                .setAllowedOriginPatterns(allowedPatterns);
    }
}
