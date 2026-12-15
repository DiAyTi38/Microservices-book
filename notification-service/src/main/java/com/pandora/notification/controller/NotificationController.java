package com.pandora.notification.controller;

import com.pandora.notification.common.PagedResponse;
import com.pandora.notification.dto.DueReminderJobRunResponse;
import com.pandora.notification.dto.InboxResponse;
import com.pandora.notification.dto.JobExecutionLogResponse;
import com.pandora.notification.dto.MarkAllReadResponse;
import com.pandora.notification.dto.NotificationResponse;
import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.enums.JobTriggerType;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;
import com.pandora.notification.security.UserPrincipal;
import com.pandora.notification.service.DueReminderJobService;
import com.pandora.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "Email & In-App Notification Dispatch, Inbox, and Due-Reminder Cron Management")
public class NotificationController {

    private final NotificationService notificationService;
    private final DueReminderJobService dueReminderJobService;

    @PostMapping("/send")
    @Operation(summary = "Send an email and/or in-app notification (idempotent by dedupKey, best-effort SMTP)")
    public ResponseEntity<NotificationResponse> sendNotification(
            @Valid @RequestBody SendNotificationRequest request) {
        NotificationResponse response = notificationService.send(request);
        HttpStatus status = response.status() == NotificationStatus.FAILED
                ? HttpStatus.ACCEPTED
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/inbox/{patronId}")
    @Operation(summary = "Get paginated in-app notification inbox and unread count for a patron")
    public ResponseEntity<InboxResponse> getInbox(
            @PathVariable Long patronId,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.getInbox(patronId, isRead, type, page, size, principal));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a single notification as read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.markAsRead(id, principal));
    }

    @PatchMapping("/inbox/{patronId}/read-all")
    @Operation(summary = "Mark all in-app notifications of a patron as read")
    public ResponseEntity<MarkAllReadResponse> markAllAsRead(
            @PathVariable Long patronId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.markAllAsRead(patronId, principal));
    }

    @PostMapping("/jobs/due-reminders/run")
    @Operation(summary = "Manually trigger the Due-Date Reminder Dispatcher job (Trigger Run Now)")
    public ResponseEntity<DueReminderJobRunResponse> triggerDueReminderJob() {
        return ResponseEntity.ok(dueReminderJobService.runDueDateReminders(JobTriggerType.MANUAL));
    }

    @GetMapping("/logs")
    @Operation(summary = "Query paginated notification dispatch logs")
    public ResponseEntity<PagedResponse<NotificationResponse>> getNotificationLogs(
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(required = false) NotificationChannel channel,
            @RequestParam(required = false) Long patronId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notificationService.getNotificationLogs(status, type, channel, patronId, page, size));
    }

    @GetMapping("/logs/jobs")
    @Operation(summary = "Query paginated background job execution logs")
    public ResponseEntity<PagedResponse<JobExecutionLogResponse>> getJobExecutionLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notificationService.getJobExecutionLogs(page, size));
    }
}
