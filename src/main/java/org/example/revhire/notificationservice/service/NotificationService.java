package org.example.revhire.notificationservice.service;

import org.example.revhire.notificationservice.model.Notification;
import org.example.revhire.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final JavaMailSender mailSender;

    @Transactional
    public void createAndSendNotification(Map<String, Object> payload) {
        Long recipientId = Long.parseLong(payload.get("recipientId").toString());
        String type = (String) payload.get("type");
        String message = (String) payload.get("message");
        String recipientEmail = (String) payload.getOrDefault("recipientEmail", null);

        Long jobId = payload.containsKey("jobId") ? Long.parseLong(payload.get("jobId").toString()) : null;
        Long applicationId = payload.containsKey("applicationId") ? Long.parseLong(payload.get("applicationId").toString()) : null;

        // Save in-app notification
        Notification notification = Notification.builder()
            .recipientId(recipientId)
            .recipientEmail(recipientEmail)
            .type(type)
            .message(message)
            .jobId(jobId)
            .applicationId(applicationId)
            .isRead(false)
            .build();

        notificationRepository.save(notification);
        log.info("Notification saved for user {}: {}", recipientId, message);

        // Send email asynchronously if email is provided
        if (recipientEmail != null && !recipientEmail.isBlank()) {
            sendEmailNotification(recipientEmail, type, message);
        }
    }

    @Async
    public void sendEmailNotification(String email, String type, String message) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true);
            helper.setTo(email);
            helper.setSubject("RevHire Notification - " + formatType(type));
            helper.setText(buildEmailHtml(message, type), true);
            mailSender.send(mimeMessage);
            log.info("Email notification sent to {}", email);
        } catch (MessagingException e) {
            log.error("Failed to send email to {}: {}", email, e.getMessage());
        }
    }

    public List<Notification> getUserNotifications(Long userId) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
    }

    public List<Notification> getUnreadNotifications(Long userId) {
        return notificationRepository.findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(userId);
    }

    public long getUnreadCount(Long userId) {
        return notificationRepository.countByRecipientIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            n.setRead(true);
            notificationRepository.save(n);
        });
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllAsRead(userId);
    }

    @Transactional
    public void deleteNotification(Long id) {
        notificationRepository.deleteById(id);
    }

    @Transactional
    public void clearAll(Long userId) {
        notificationRepository.deleteByRecipientId(userId);
    }

    private String formatType(String type) {
        return type.replace("_", " ").toLowerCase()
            .substring(0, 1).toUpperCase() + type.replace("_", " ").toLowerCase().substring(1);
    }

    private String buildEmailHtml(String message, String type) {
        return """
            <html>
            <body style="font-family: Arial, sans-serif; background-color: #f4f4f4; padding: 20px;">
              <div style="max-width: 600px; margin: 0 auto; background: white; border-radius: 10px; padding: 30px;">
                <h2 style="color: #6366f1;">RevHire Notification</h2>
                <div style="background: #f0f0ff; padding: 15px; border-radius: 8px; border-left: 4px solid #6366f1;">
                  <p style="margin: 0;">%s</p>
                </div>
                <p style="color: #888; margin-top: 20px;">Log in to RevHire to view more details.</p>
                <hr/>
                <p style="color: #888; font-size: 12px;">RevHire Team</p>
              </div>
            </body>
            </html>
            """.formatted(message);
    }
}
