package com.pandora.notification.security;

import com.pandora.notification.common.exception.ForbiddenAccessException;
import com.pandora.notification.common.exception.GlobalExceptionHandler;
import com.pandora.notification.config.SecurityConfig;
import com.pandora.notification.controller.NotificationController;
import com.pandora.notification.dto.DueReminderJobRunResponse;
import com.pandora.notification.dto.InboxResponse;
import com.pandora.notification.dto.NotificationResponse;
import com.pandora.notification.enums.JobExecutionStatus;
import com.pandora.notification.enums.JobTriggerType;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;
import com.pandora.notification.service.DueReminderJobService;
import com.pandora.notification.service.NotificationService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NotificationController.class)
@Import({
        SecurityConfig.class,
        InternalApiKeyFilter.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt-secret=TestJwtSecretKey_MustBeAtLeast32CharactersLong_2026!",
        "app.security.internal-api-secret=TestInternalSecret_2026!"
})
class SecurityAndIdorWebMvcTest {

    private static final String JWT_SECRET = "TestJwtSecretKey_MustBeAtLeast32CharactersLong_2026!";
    private static final String INTERNAL_SECRET = "TestInternalSecret_2026!";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private DueReminderJobService dueReminderJobService;

    @Test
    void invalidInternalSecretReturns401WithStandardErrorCode() throws Exception {
        mockMvc.perform(post("/api/notifications/send")
                        .header("X-Internal-Secret", "wrong-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronId\":2,\"type\":\"LOAN_CHECKOUT\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTERNAL_SECRET"));
    }

    @Test
    void validInternalSecretCanCallSendNotification() throws Exception {
        when(notificationService.send(any())).thenReturn(new NotificationResponse(
                1L, 2L, "reader1@pandora.local", NotificationType.LOAN_CHECKOUT,
                NotificationChannel.BOTH, "Title", "Body", 1L, "k1",
                NotificationStatus.SENT, false, null, OffsetDateTime.now(), OffsetDateTime.now(), false
        ));

        mockMvc.perform(post("/api/notifications/send")
                        .header("X-Internal-Secret", INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronId\":2,\"recipientEmail\":\"reader1@pandora.local\",\"type\":\"LOAN_CHECKOUT\",\"channel\":\"BOTH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"));
    }

    @Test
    void readerCannotCallSendOrTriggerJobsOrLogs() throws Exception {
        String readerJwt = buildJwt(2L, "reader1", "READER", "PDR-2026-0001");

        mockMvc.perform(post("/api/notifications/send")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronId\":2,\"type\":\"LOAN_CHECKOUT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        mockMvc.perform(post("/api/notifications/jobs/due-reminders/run")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications/logs/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void readerCanAccessOwnInboxButGets403OnAnotherPatronsInbox() throws Exception {
        String readerJwt = buildJwt(2L, "reader1", "READER", "PDR-2026-0001");

        when(notificationService.getInbox(eq(2L), any(), any(), eq(0), eq(20), any()))
                .thenReturn(new InboxResponse(List.of(), 0, 20, 0, 0, 0));
        when(notificationService.getInbox(eq(5L), any(), any(), eq(0), eq(20), any()))
                .thenThrow(new ForbiddenAccessException("FORBIDDEN_PATRON_ACCESS", "IDOR blocked"));

        mockMvc.perform(get("/api/notifications/inbox/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(get("/api/notifications/inbox/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_PATRON_ACCESS"));
    }

    @Test
    void librarianCanTriggerDueReminderJob() throws Exception {
        String librarianJwt = buildJwt(1L, "librarian", "LIBRARIAN", null);
        when(dueReminderJobService.runDueDateReminders(JobTriggerType.MANUAL))
                .thenReturn(new DueReminderJobRunResponse(
                        10L, DueReminderJobService.JOB_NAME, JobTriggerType.MANUAL,
                        1, 1, 0, 0, 50L, JobExecutionStatus.SUCCESS, "OK", OffsetDateTime.now()
                ));

        mockMvc.perform(post("/api/notifications/jobs/due-reminders/run")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.sentCount").value(1));
    }

    @Test
    void unauthenticatedRequestReturns401Json() throws Exception {
        mockMvc.perform(get("/api/notifications/inbox/2"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void sendReturns202AcceptedWhenBestEffortSmtpDeliveryFails() throws Exception {
        when(notificationService.send(any())).thenReturn(new NotificationResponse(
                2L, 5L, "reader4@pandora.local", NotificationType.OVERDUE_LOCK_NOTICE,
                NotificationChannel.BOTH, "Alert", "Body", 4L, "OVERDUE_LOCK:LOAN_4",
                NotificationStatus.FAILED, false, "Mailpit unreachable",
                null, OffsetDateTime.now(), false
        ));

        mockMvc.perform(post("/api/notifications/send")
                        .header("X-Internal-Secret", INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronId\":5,\"recipientEmail\":\"reader4@pandora.local\",\"type\":\"OVERDUE_LOCK_NOTICE\",\"channel\":\"BOTH\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Mailpit unreachable"));
    }

    @Test
    void markAsReadAndLogsRespectRbacAndIdor() throws Exception {
        String readerJwt = buildJwt(2L, "reader1", "READER", "PDR-2026-0001");
        String adminJwt = buildJwt(99L, "admin", "ADMIN", null);

        when(notificationService.markAsRead(eq(1L), any())).thenReturn(new NotificationResponse(
                1L, 2L, "reader1@pandora.local", NotificationType.LOAN_CHECKOUT,
                NotificationChannel.BOTH, "Checkout", "Body", 1L, "k1",
                NotificationStatus.SENT, true, null, OffsetDateTime.now(), OffsetDateTime.now(), false
        ));
        when(notificationService.getNotificationLogs(any(), any(), any(), any(), eq(0), eq(20)))
                .thenReturn(new com.pandora.notification.common.PagedResponse<>(List.of(), 0, 20, 0, 0));
        when(notificationService.getJobExecutionLogs(eq(0), eq(20)))
                .thenReturn(new com.pandora.notification.common.PagedResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/notifications/1/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRead").value(true));

        mockMvc.perform(get("/api/notifications/logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(get("/api/notifications/logs/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    private String buildJwt(Long userId, String username, String role, String cardNumber) {
        var builder = Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)));
        if (cardNumber != null) {
            builder.claim("cardNumber", cardNumber);
        }
        return builder
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
