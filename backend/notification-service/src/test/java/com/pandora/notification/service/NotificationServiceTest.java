package com.pandora.notification.service;

import com.pandora.notification.common.exception.ForbiddenAccessException;
import com.pandora.notification.dto.NotificationResponse;
import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.entity.Notification;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;
import com.pandora.notification.repository.JobExecutionLogRepository;
import com.pandora.notification.repository.NotificationRepository;
import com.pandora.notification.security.RoleName;
import com.pandora.notification.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private JobExecutionLogRepository jobExecutionLogRepository;
    @Mock
    private EmailTemplateService emailTemplateService;
    @Mock
    private EmailSenderService emailSenderService;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository, jobExecutionLogRepository, emailTemplateService, emailSenderService);
    }

    @Test
    void skipsDuplicateWhenExistingRecordIsAlreadySent() throws Exception {
        Notification existing = Notification.builder()
                .id(10L)
                .patronId(3L)
                .recipientEmail("reader2@pandora.local")
                .type(NotificationType.DUE_REMINDER)
                .channel(NotificationChannel.BOTH)
                .title("Reminder")
                .content("Summary")
                .dedupKey("DUE_REMINDER:LOAN_2:2026-12-15")
                .status(NotificationStatus.SENT)
                .sentAt(OffsetDateTime.now())
                .build();

        when(notificationRepository.findByDedupKey("DUE_REMINDER:LOAN_2:2026-12-15"))
                .thenReturn(Optional.of(existing));

        SendNotificationRequest req = new SendNotificationRequest(
                3L, "reader2@pandora.local", "Reader 2",
                NotificationType.DUE_REMINDER, NotificationChannel.BOTH,
                "Reminder", null, 2L, "DUE_REMINDER:LOAN_2:2026-12-15", Map.of()
        );

        NotificationResponse response = notificationService.send(req);

        assertThat(response.deduplicated()).isTrue();
        assertThat(response.status()).isEqualTo(NotificationStatus.SENT);
        verify(emailSenderService, never()).sendHtmlEmail(anyString(), anyString(), anyString());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void retriesAndUpdatesExistingRowWhenPreviousAttemptFailed() throws Exception {
        Notification priorFailed = Notification.builder()
                .id(11L)
                .patronId(3L)
                .recipientEmail("reader2@pandora.local")
                .type(NotificationType.DUE_REMINDER)
                .channel(NotificationChannel.BOTH)
                .title("Reminder")
                .content("Summary")
                .dedupKey("DUE_REMINDER:LOAN_2:2026-12-15")
                .status(NotificationStatus.FAILED)
                .errorMessage("SMTP down")
                .build();

        when(notificationRepository.findByDedupKey("DUE_REMINDER:LOAN_2:2026-12-15"))
                .thenReturn(Optional.of(priorFailed));
        when(emailTemplateService.resolveTitle(any())).thenReturn("Reminder");
        when(emailTemplateService.buildInAppContent(any())).thenReturn("Clean summary");
        when(emailTemplateService.renderEmailHtml(any(), anyString())).thenReturn("<html>OK</html>");
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        SendNotificationRequest req = new SendNotificationRequest(
                3L, "reader2@pandora.local", "Reader 2",
                NotificationType.DUE_REMINDER, NotificationChannel.BOTH,
                "Reminder", null, 2L, "DUE_REMINDER:LOAN_2:2026-12-15", Map.of()
        );

        NotificationResponse response = notificationService.send(req);

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.deduplicated()).isFalse();
        assertThat(response.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(response.errorMessage()).isNull();
        verify(emailSenderService).sendHtmlEmail("reader2@pandora.local", "Reminder", "<html>OK</html>");
    }

    @Test
    void recordsFailedStatusWithoutThrowingWhenSmtpFails() throws Exception {
        when(emailTemplateService.resolveTitle(any())).thenReturn("Lock Notice");
        when(emailTemplateService.buildInAppContent(any())).thenReturn("Card locked");
        when(emailTemplateService.renderEmailHtml(any(), anyString())).thenReturn("<html>Lock</html>");
        doThrow(new MailSendException("Connection refused to Mailpit:1025"))
                .when(emailSenderService).sendHtmlEmail(anyString(), anyString(), anyString());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(99L);
            return n;
        });

        SendNotificationRequest req = new SendNotificationRequest(
                5L, "reader4@pandora.local", "Reader 4",
                NotificationType.OVERDUE_LOCK_NOTICE, NotificationChannel.BOTH,
                null, null, 4L, "   ", Map.of()
        );

        NotificationResponse response = notificationService.send(req);

        assertThat(response.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(response.dedupKey()).isNull();
        assertThat(response.errorMessage()).contains("Mailpit:1025");
    }

    @Test
    void inAppOnlyChannelDoesNotInvokeSmtp() throws Exception {
        when(emailTemplateService.resolveTitle(any())).thenReturn("Checkout");
        when(emailTemplateService.buildInAppContent(any())).thenReturn("Checked out");
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(15L);
            return n;
        });

        SendNotificationRequest req = new SendNotificationRequest(
                2L, null, "Reader 1",
                NotificationType.LOAN_CHECKOUT, NotificationChannel.IN_APP,
                null, null, 1L, null, Map.of()
        );

        NotificationResponse response = notificationService.send(req);

        assertThat(response.status()).isEqualTo(NotificationStatus.SENT);
        verify(emailSenderService, never()).sendHtmlEmail(anyString(), anyString(), anyString());
    }

    @Test
    void readerCannotMarkAnotherPatronsNotificationAsRead() {
        Notification otherPatronsNotification = Notification.builder()
                .id(50L)
                .patronId(5L)
                .read(false)
                .build();
        when(notificationRepository.findById(50L)).thenReturn(Optional.of(otherPatronsNotification));

        UserPrincipal reader1 = new UserPrincipal(2L, "reader1", RoleName.READER, "PDR-2026-0001");

        assertThatThrownBy(() -> notificationService.markAsRead(50L, reader1))
                .isInstanceOf(ForbiddenAccessException.class);
    }
}
