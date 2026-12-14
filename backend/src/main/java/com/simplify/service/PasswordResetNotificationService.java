package com.simplify.service;

import com.simplify.config.PasswordResetProperties;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;

/**
 * Sends HTML password-reset emails via configured SMTP (Hostinger).
 */
@Service
public class PasswordResetNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetNotificationService.class);

    private final JavaMailSender mailSender;
    private final PasswordResetProperties passwordResetProperties;

    public PasswordResetNotificationService(
            JavaMailSender mailSender,
            PasswordResetProperties passwordResetProperties) {
        this.mailSender = mailSender;
        this.passwordResetProperties = passwordResetProperties;
    }

    public void sendPasswordResetEmail(String toEmail, String displayName, String resetLink, String rawToken) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

            String fromEmail = passwordResetProperties.getFromEmail();
            String fromName = passwordResetProperties.getFromName();
            helper.setFrom(new InternetAddress(fromEmail, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(toEmail);
            helper.setSubject("Reset your S-IMPLIFY password");
            helper.setText(buildHtmlBody(displayName, resetLink, rawToken), true);

            mailSender.send(message);
            log.info("Password reset email sent to {}", toEmail);
        } catch (Exception e) {
            // Do not fail the API (avoids email enumeration); log for ops.
            log.error("Failed to send password reset email to {}: {}", toEmail, e.getMessage(), e);
        }
    }

    private String buildHtmlBody(String displayName, String resetLink, String rawToken) {
        String name = StringUtils.hasText(displayName) ? escapeHtml(displayName.trim()) : "there";
        String safeLink = escapeHtml(resetLink);
        String safeToken = escapeHtml(rawToken);
        long hours = Math.max(1, passwordResetProperties.getExpirationMs() / 3_600_000L);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Reset your password</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f4f6f8;font-family:Arial,Helvetica,sans-serif;color:#1f2937;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#f4f6f8;padding:32px 12px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:560px;background:#ffffff;border-radius:12px;overflow:hidden;box-shadow:0 4px 16px rgba(15,23,42,0.08);">
                          <tr>
                            <td style="background:#0f766e;padding:24px 28px;">
                              <div style="font-size:22px;font-weight:700;color:#ffffff;letter-spacing:0.5px;">S-IMPLIFY</div>
                              <div style="margin-top:4px;font-size:13px;color:#ccfbf1;">Password reset request</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:28px;">
                              <p style="margin:0 0 16px;font-size:16px;line-height:1.5;">Hi %s,</p>
                              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#374151;">
                                We received a request to reset the password for your S-IMPLIFY account.
                                Click the button below to choose a new password. This link expires in <strong>%d hour(s)</strong>.
                              </p>
                              <table role="presentation" cellspacing="0" cellpadding="0" style="margin:24px 0;">
                                <tr>
                                  <td style="border-radius:8px;background:#0f766e;">
                                    <a href="%s" style="display:inline-block;padding:12px 22px;font-size:15px;font-weight:600;color:#ffffff;text-decoration:none;">
                                      Reset password
                                    </a>
                                  </td>
                                </tr>
                              </table>
                              <p style="margin:0 0 8px;font-size:13px;color:#6b7280;">Or copy and paste this link into your browser:</p>
                              <p style="margin:0 0 20px;font-size:12px;line-height:1.5;word-break:break-all;color:#0f766e;">%s</p>
                              <p style="margin:0 0 8px;font-size:13px;color:#6b7280;">Your reset token:</p>
                              <p style="margin:0 0 20px;padding:12px 14px;background:#f3f4f6;border-radius:8px;font-family:Consolas,Monaco,monospace;font-size:12px;line-height:1.5;word-break:break-all;color:#111827;">%s</p>
                              <p style="margin:0;font-size:13px;line-height:1.6;color:#6b7280;">
                                If you did not request a password reset, you can safely ignore this email.
                                Your password will remain unchanged.
                              </p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:16px 28px 24px;border-top:1px solid #e5e7eb;font-size:12px;color:#9ca3af;">
                              This message was sent by S-IMPLIFY · support@s-implify.tech
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(name, hours, safeLink, safeLink, safeToken);
    }

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
