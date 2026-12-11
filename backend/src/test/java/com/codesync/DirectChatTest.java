package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.model.User;
import com.codesync.repository.DirectMessageRepository;
import com.codesync.repository.UserRepository;
import com.codesync.service.AuthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class DirectChatTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DirectMessageRepository directMessageRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testUsernameSearchAndTelegramDirectMessaging() throws Exception {
        long ts = System.currentTimeMillis();
        String aliceName = "alice_" + ts;
        String bobName = "bob_" + ts;

        AuthDto.AuthResponse aliceAuth = registerUser(aliceName, "Alice Tester");
        AuthDto.AuthResponse bobAuth = registerUser(bobName, "Bob Developer");
        User alice = userRepository.findByUsername(aliceName).orElseThrow();
        User bob = userRepository.findByUsername(bobName).orElseThrow();

        try {
            // 1. Unauthenticated access rejected
            mockMvc.perform(get("/api/direct-chat/users?query=" + bobName))
                    .andExpect(status().isForbidden());

            // 2. Search by @username finds Bob (and excludes self / passwordHash)
            MvcResult searchRes = mockMvc.perform(get("/api/direct-chat/users?query=@" + bobName)
                            .header("Authorization", "Bearer " + aliceAuth.getToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data[0].username").value(bobName))
                    .andReturn();
            String rawSearch = searchRes.getResponse().getContentAsString();
            assertFalse(rawSearch.contains("passwordHash"));

            // 3. Alice sends text + code snippet messages to Bob by username
            mockMvc.perform(post("/api/direct-chat/messages")
                            .header("Authorization", "Bearer " + aliceAuth.getToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"receiverUsername\":\"" + bobName + "\",\"content\":\"Hey Bob!\"}")
                    )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.senderUsername").value(aliceName))
                    .andExpect(jsonPath("$.data.read").value(false));

            mockMvc.perform(post("/api/direct-chat/messages")
                            .header("Authorization", "Bearer " + aliceAuth.getToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"receiverId\":" + bob.getId() + ",\"content\":\"print(42)\",\"messageType\":\"CODE\",\"codeLanguage\":\"python\"}")
                    )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.messageType").value("CODE"))
                    .andExpect(jsonPath("$.data.codeLanguage").value("python"));

            // 4. Bob sees conversation summary with unreadCount == 2
            mockMvc.perform(get("/api/direct-chat/conversations")
                            .header("Authorization", "Bearer " + bobAuth.getToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].peer.username").value(aliceName))
                    .andExpect(jsonPath("$.data[0].unreadCount").value(2));

            // 5. Bob opens thread -> receives both messages & marks unread incoming messages read
            MvcResult threadRes = mockMvc.perform(get("/api/direct-chat/messages/" + aliceName)
                            .header("Authorization", "Bearer " + bobAuth.getToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.peer.username").value(aliceName))
                    .andExpect(jsonPath("$.data.messages.length()").value(2))
                    .andReturn();

            JsonNode threadJson = objectMapper.readTree(threadRes.getResponse().getContentAsString());
            assertTrue(threadJson.path("data").path("messages").get(0).path("read").asBoolean());

            // 6. Unread count drops to 0 after opening chat
            mockMvc.perform(get("/api/direct-chat/conversations")
                            .header("Authorization", "Bearer " + bobAuth.getToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].unreadCount").value(0));
        } finally {
            String key = com.codesync.model.DirectMessage.buildConversationKey(alice.getId(), bob.getId());
            directMessageRepository.deleteAll(directMessageRepository.findByConversationKeyOrderByCreatedAtAscIdAsc(key));
            userRepository.delete(alice);
            userRepository.delete(bob);
        }
    }

    private AuthDto.AuthResponse registerUser(String username, String fullName) {
        AuthDto.RegisterRequest req = new AuthDto.RegisterRequest();
        req.setUsername(username);
        req.setEmail(username + "@example.com");
        req.setPassword("password123");
        req.setFullName(fullName);
        return authService.register(req);
    }
}
