package com.codesync;

import com.codesync.dto.AuthDto;
import com.codesync.model.PasswordResetOtp;
import com.codesync.repository.PasswordResetOtpRepository;
import com.codesync.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.mail.username=codesync.test@gmail.com"})
@AutoConfigureMockMvc
public class ForgotPasswordAndMailTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetOtpRepository otpRepository;

    @MockBean
    private JavaMailSender mailSender;

    @BeforeEach
    void setupMailMock() {
        reset(mailSender);
        when(mailSender.createMimeMessage())
                .thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void testForgotPasswordOtpVerifyResetAndTimestampedConfirmationMail() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());
        String uname = "resetuser_" + ts;
        String email = uname + "@example.com";

        AuthDto.RegisterRequest reg = new AuthDto.RegisterRequest();
        reg.setUsername(uname);
        reg.setEmail(email);
        reg.setFullName("Reset Tester");
        reg.setPassword("OldPass123!");

        try {
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(reg)))
                    .andExpect(status().isOk());

            // 1. Unknown email returns generic 200 OK without dispatching email (prevents enumeration)
            mockMvc.perform(post("/api/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"unknown_" + ts + "@example.com\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.message").value("If an account exists for that email, a 6-digit OTP has been sent."));

            verify(mailSender, never()).send(any(MimeMessage.class));

            // 2. Valid email sends OTP email via JavaMailSender
            mockMvc.perform(post("/api/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.expiresInMinutes").value(10));

            ArgumentCaptor<MimeMessage> mailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
            verify(mailSender, times(1)).send(mailCaptor.capture());

            MimeMessage otpMime = mailCaptor.getValue();
            String otpSubject = otpMime.getSubject();
            assertNotNull(otpSubject);
            assertTrue(otpSubject.contains("CodeSync Password Reset OTP"));

            String otpHtml = extractHtmlBody(otpMime);
            assertTrue(otpHtml.contains("Reset Tester"));
            assertTrue(otpHtml.contains("Expires in 10 minutes"));

            Matcher m = Pattern.compile("(\\d{6})").matcher(otpSubject);
            assertTrue(m.find(), "OTP subject should contain 6-digit code");
            String otpCode = m.group(1);

            PasswordResetOtp stored = otpRepository.findTopByEmailOrderByCreatedAtDesc(email).orElseThrow();
            assertNotEquals(otpCode, stored.getOtpHash(), "OTP must be stored hashed");

            // 3. Wrong OTP is rejected and increments attempt counter
            mockMvc.perform(post("/api/auth/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"otp\":\"000000\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false));

            // 4. Correct OTP passes verification
            mockMvc.perform(post("/api/auth/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"otp\":\"" + otpCode + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.verified").value(true));

            // 5. Mismatched confirmPassword is rejected
            AuthDto.ResetPasswordRequest mismatchReq = new AuthDto.ResetPasswordRequest();
            mismatchReq.setEmail(email);
            mismatchReq.setOtp(otpCode);
            mismatchReq.setNewPassword("NewPass456!");
            mismatchReq.setConfirmPassword("Different789!");

            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(mismatchReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("New password and confirm password do not match"));

            // 6. Matching password reset succeeds and sends timestamped confirmation email
            AuthDto.ResetPasswordRequest validReset = new AuthDto.ResetPasswordRequest();
            validReset.setEmail(email);
            validReset.setOtp(otpCode);
            validReset.setNewPassword("NewPass456!");
            validReset.setConfirmPassword("NewPass456!");

            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validReset)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.updatedAt").isNotEmpty());

            ArgumentCaptor<MimeMessage> allMails = ArgumentCaptor.forClass(MimeMessage.class);
            verify(mailSender, times(2)).send(allMails.capture());
            MimeMessage confirmMime = allMails.getAllValues().get(1);
            assertTrue(confirmMime.getSubject().contains("CodeSync Security Alert: Password Updated on "));
            String confirmHtml = extractHtmlBody(confirmMime);
            assertTrue(confirmHtml.contains("Updated On"));
            assertTrue(confirmHtml.contains("Security Update Confirmed"));

            // 7. Reusing consumed OTP must fail
            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validReset)))
                    .andExpect(status().isBadRequest());

            // 8. Expired OTP fails cleanly
            stored.setUsed(false);
            stored.setExpiresAt(LocalDateTime.now().minusMinutes(1));
            otpRepository.save(stored);
            mockMvc.perform(post("/api/auth/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"otp\":\"" + otpCode + "\"}"))
                    .andExpect(status().isBadRequest());

            // 9. Login works with updated password
            AuthDto.LoginRequest loginReq = new AuthDto.LoginRequest();
            loginReq.setUsernameOrEmail(email);
            loginReq.setPassword("NewPass456!");
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(loginReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").isNotEmpty());
        } finally {
            otpRepository.deleteByEmail(email);
            userRepository.findByUsername(uname).ifPresent(userRepository::delete);
        }
    }

    private String extractHtmlBody(MimeMessage mimeMessage) throws Exception {
        mimeMessage.saveChanges();
        Object content = mimeMessage.getContent();
        if (content instanceof String s) return s;
        if (content instanceof Multipart mp) {
            return extractFromMultipart(mp);
        }
        return new String(mimeMessage.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }

    private String extractFromMultipart(Multipart mp) throws Exception {
        for (int i = 0; i < mp.getCount(); i++) {
            BodyPart part = mp.getBodyPart(i);
            if (part.isMimeType("text/html")) {
                return String.valueOf(part.getContent());
            }
            if (part.getContent() instanceof Multipart nested) {
                String res = extractFromMultipart(nested);
                if (!res.isEmpty()) return res;
            }
        }
        return "";
    }
}
