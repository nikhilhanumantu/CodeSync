package com.codesync.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private static final DateTimeFormatter DISPLAY_TIME_FMT =
            DateTimeFormatter.ofPattern("MMMM dd, yyyy 'at' hh:mm:ss a z");

    private final JavaMailSender mailSender;
    private final String mailUsername;
    private final String fromName;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${codesync.mail.from-name:CodeSync Security}") String fromName) {
        this.mailSender = mailSender;
        this.mailUsername = mailUsername;
        this.fromName = fromName;
    }

    /** Sends the 6-digit password reset OTP email with CodeSync branding. */
    public void sendPasswordResetOtpEmail(String toEmail, String displayName, String otpCode, int expiryMinutes) {
        String safeName = HtmlUtils.htmlEscape(displayName != null && !displayName.isBlank() ? displayName : "Developer");
        String safeEmail = HtmlUtils.htmlEscape(toEmail);
        String safeOtp = HtmlUtils.htmlEscape(otpCode);

        String html = buildEmailShell(
                "Password Verification OTP",
                "Security Verification Required",
                "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.65;color:#cbd5e1;\">"
                        + "Hi <strong style=\"color:#ffffff;\">" + safeName + "</strong>,</p>"
                        + "<p style=\"margin:0 0 22px;font-size:15px;line-height:1.65;color:#cbd5e1;\">"
                        + "We received a request to reset the password for your CodeSync account "
                        + "(<span style=\"color:#c4b5fd;\">" + safeEmail + "</span>). "
                        + "Enter the 6-digit verification code below to continue:</p>"
                        + "<div style=\"margin:24px 0;padding:24px 20px;border-radius:16px;"
                        + "background:linear-gradient(135deg,#18123b 0%,#261859 100%);"
                        + "border:1px solid #6c30f5;text-align:center;\">"
                        + "<div style=\"font-size:11px;font-weight:700;letter-spacing:2.4px;"
                        + "text-transform:uppercase;color:#a78bfa;margin-bottom:10px;\">One-Time Verification Code</div>"
                        + "<div style=\"font-family:'Courier New',Consolas,monospace;font-size:36px;"
                        + "font-weight:800;letter-spacing:10px;color:#ffffff;padding:8px 0;\">"
                        + safeOtp
                        + "</div>"
                        + "<div style=\"display:inline-block;margin-top:10px;padding:5px 12px;border-radius:999px;"
                        + "background:rgba(16,185,129,0.16);border:1px solid rgba(52,211,153,0.4);"
                        + "font-size:12px;font-weight:600;color:#6ee7b7;\">Expires in " + expiryMinutes + " minutes</div>"
                        + "</div>"
                        + "<p style=\"margin:20px 0 0;font-size:13px;line-height:1.6;color:#94a3b8;\">"
                        + "Never share this OTP with anyone. If you did not request a password reset, you can safely ignore this email — your account stays secure."
                        + "</p>"
        );

        String plainText = "Hi " + (displayName != null && !displayName.isBlank() ? displayName : "Developer") + ",\n\n"
                + "Your CodeSync password reset OTP is: " + otpCode + "\n"
                + "This code is valid for " + expiryMinutes + " minutes.\n\n"
                + "If you did not request a password reset, you can safely ignore this email.\n"
                + "- CodeSync Security";

        sendHtmlEmail(toEmail, "CodeSync Password Reset OTP: " + otpCode, plainText, html);
    }

    /** Sends the password-updated security confirmation email with exact timestamp. */
    public String sendPasswordUpdatedEmail(String toEmail, String displayName, LocalDateTime updatedAt, ZoneId zoneId) {
        ZonedDateTime zoned = ZonedDateTime.of(updatedAt, zoneId != null ? zoneId : ZoneId.systemDefault());
        String formattedTimestamp = DISPLAY_TIME_FMT.format(zoned);

        String safeName = HtmlUtils.htmlEscape(displayName != null && !displayName.isBlank() ? displayName : "Developer");
        String safeEmail = HtmlUtils.htmlEscape(toEmail);
        String safeTimestamp = HtmlUtils.htmlEscape(formattedTimestamp);

        String html = buildEmailShell(
                "Password Updated",
                "Your CodeSync Password Has Been Changed",
                "<div style=\"display:inline-block;margin-bottom:18px;padding:6px 14px;border-radius:999px;"
                        + "background:rgba(16,185,129,0.16);border:1px solid rgba(52,211,153,0.45);"
                        + "font-size:12px;font-weight:700;color:#34d399;\">&#10003; Security Update Confirmed</div>"
                        + "<p style=\"margin:0 0 14px;font-size:15px;line-height:1.65;color:#cbd5e1;\">"
                        + "Hi <strong style=\"color:#ffffff;\">" + safeName + "</strong>,</p>"
                        + "<p style=\"margin:0 0 20px;font-size:15px;line-height:1.65;color:#cbd5e1;\">"
                        + "This is a confirmation that the password for your CodeSync account has been updated successfully."
                        + "</p>"
                        + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                        + "style=\"border-collapse:separate;border-spacing:0;background:#141033;"
                        + "border:1px solid rgba(139,92,246,0.35);border-radius:14px;overflow:hidden;margin:18px 0 22px;\">"
                        + "<tr><td style=\"padding:14px 18px;border-bottom:1px solid rgba(148,163,184,0.14);font-size:12px;color:#94a3b8;text-transform:uppercase;letter-spacing:1px;\">Account</td>"
                        + "<td style=\"padding:14px 18px;border-bottom:1px solid rgba(148,163,184,0.14);font-size:14px;font-weight:600;color:#ffffff;text-align:right;\">" + safeEmail + "</td></tr>"
                        + "<tr><td style=\"padding:14px 18px;border-bottom:1px solid rgba(148,163,184,0.14);font-size:12px;color:#94a3b8;text-transform:uppercase;letter-spacing:1px;\">Updated On</td>"
                        + "<td style=\"padding:14px 18px;border-bottom:1px solid rgba(148,163,184,0.14);font-size:14px;font-weight:700;color:#c4b5fd;text-align:right;\">" + safeTimestamp + "</td></tr>"
                        + "<tr><td style=\"padding:14px 18px;font-size:12px;color:#94a3b8;text-transform:uppercase;letter-spacing:1px;\">Verification</td>"
                        + "<td style=\"padding:14px 18px;font-size:14px;font-weight:600;color:#34d399;text-align:right;\">Verified Email OTP</td></tr>"
                        + "</table>"
                        + "<div style=\"padding:14px 16px;border-radius:12px;background:rgba(244,63,94,0.08);"
                        + "border:1px solid rgba(251,113,133,0.28);font-size:13px;line-height:1.6;color:#fda4af;\">"
                        + "<strong>Didn't make this change?</strong> Please reset your password immediately and review your active CodeSync sessions."
                        + "</div>"
        );

        String plainText = "Hi " + (displayName != null && !displayName.isBlank() ? displayName : "Developer") + ",\n\n"
                + "Your CodeSync password (" + toEmail + ") was updated on " + formattedTimestamp + " via verified OTP.\n\n"
                + "If you did not perform this change, please reset your password immediately.\n"
                + "- CodeSync Security";

        sendHtmlEmail(toEmail, "CodeSync Security Alert: Password Updated on " + formattedTimestamp, plainText, html);
        return formattedTimestamp;
    }

    private void sendHtmlEmail(String toEmail, String subject, String plainText, String htmlContent) {
        if (mailUsername == null || mailUsername.isBlank()) {
            throw new IllegalStateException(
                    "SMTP sender email (spring.mail.username / MAIL_USERNAME) is not configured.");
        }
        String sender = mailUsername.trim();
        try {
            log.info("Dispatching email via Google SMTP from={} to={} subject={}", sender, toEmail, subject);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name());
            helper.setFrom(sender, fromName);
            helper.setReplyTo(sender);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(plainText, htmlContent);
            mailSender.send(message);
            log.info("Google SMTP accepted email for to={}", toEmail);
        } catch (MessagingException | UnsupportedEncodingException | MailException ex) {
            log.error("Google SMTP send failed for to={}: {}", toEmail, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to send email via SMTP: " + ex.getMessage(), ex);
        }
    }

    private String buildEmailShell(String badgeText, String headline, String bodyHtml) {
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head>"
                + "<body style=\"margin:0;padding:24px 12px;background-color:#070514;font-family:'Segoe UI',Arial,sans-serif;color:#f8fafc;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" style=\"max-width:560px;background:linear-gradient(180deg,#0f0b2b 0%,#0b0820 100%);"
                + "border:1px solid rgba(139,92,246,0.35);border-radius:22px;overflow:hidden;\">"
                + "<tr><td style=\"padding:28px 32px 20px;background:linear-gradient(135deg,#25145a 0%,#120d36 60%,#0c1738 100%);"
                + "border-bottom:1px solid rgba(139,92,246,0.28);\">"
                + "<div style=\"display:inline-block;padding:6px 12px;border-radius:10px;background:#6c30f5;color:#ffffff;"
                + "font-weight:800;font-size:13px;letter-spacing:0.4px;\">&lt;/&gt; CodeSync</div>"
                + "<span style=\"margin-left:10px;font-size:11px;font-weight:700;letter-spacing:1.4px;text-transform:uppercase;color:#a78bfa;\">"
                + HtmlUtils.htmlEscape(badgeText)
                + "</span>"
                + "<h1 style=\"margin:16px 0 4px;font-size:22px;font-weight:800;color:#ffffff;letter-spacing:-0.3px;\">"
                + HtmlUtils.htmlEscape(headline)
                + "</h1>"
                + "<p style=\"margin:0;font-size:12px;color:#94a3b8;\">Collaborative Java Cloud IDE &bull; Automated Security Notice</p>"
                + "</td></tr>"
                + "<tr><td style=\"padding:28px 32px;\">" + bodyHtml + "</td></tr>"
                + "<tr><td style=\"padding:18px 32px;background:#080618;border-top:1px solid rgba(148,163,184,0.12);"
                + "text-align:center;font-size:11px;color:#64748b;\">"
                + "CodeSync Platform &bull; Real-time Collaborative Java Workspace<br>"
                + "Sent securely via Google SMTP TLS"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }
}
