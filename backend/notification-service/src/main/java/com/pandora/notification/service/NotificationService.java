package com.pandora.notification.service;

import com.pandora.notification.common.PagedResponse;
import com.pandora.notification.common.TimeConstants;
import com.pandora.notification.common.exception.ForbiddenAccessException;
import com.pandora.notification.common.exception.ResourceNotFoundException;
import com.pandora.notification.dto.InboxResponse;
import com.pandora.notification.dto.JobExecutionLogResponse;
import com.pandora.notification.dto.MarkAllReadResponse;
import com.pandora.notification.dto.NotificationResponse;
import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.entity.Notification;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationStatus;
import com.pandora.notification.enums.NotificationType;
import com.pandora.notification.repository.JobExecutionLogRepository;
import com.pandora.notification.repository.NotificationRepository;
import com.pandora.notification.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<NotificationChannel> IN_APP_CHANNELS =
            EnumSet.of(NotificationChannel.IN_APP, NotificationChannel.BOTH);
    private static final int MAX_ERROR_MESSAGE_LENGTH = 1000;

    private final NotificationRepository notificationRepository;
    private final JobExecutionLogRepository jobExecutionLogRepository;
    private final EmailTemplateService emailTemplateService;
    private final EmailSenderService emailSenderService;

    /**
     * Dispatches a notification with strict dedup_key idempotency, retry on prior FAILED rows,
     * and best-effort SMTP delivery (never throws on mail transport failures).
     */
    public NotificationResponse send(SendNotificationRequest request) {
        String normalizedDedupKey = normalizeBlank(request.dedupKey());
        String normalizedEmail = normalizeBlank(request.recipientEmail());
        NotificationChannel channel = request.resolvedChannel();

        Notification entity;
        if (normalizedDedupKey != null) {
            Optional<Notification> existingOpt = notificationRepository.findByDedupKey(normalizedDedupKey);
            if (existingOpt.isPresent()) {
                Notification existing = existingOpt.get();
                if (existing.getStatus() == NotificationStatus.SENT) {
                    log.debug("Skipping already SENT notification for dedupKey={}", normalizedDedupKey);
                    return NotificationResponse.from(existing, true);
                }
                log.info("Retrying prior {} notification id={} for dedupKey={}",
                        existing.getStatus(), existing.getId(), normalizedDedupKey);
                entity = existing;
            } else {
                entity = new Notification();
                entity.setRead(false);
            }
        } else {
            entity = new Notification();
            entity.setRead(false);
        }

        String title = emailTemplateService.resolveTitle(request);
        String content = emailTemplateService.buildInAppContent(request);

        entity.setPatronId(request.patronId());
        entity.setRecipientEmail(normalizedEmail);
        entity.setType(request.type());
        entity.setChannel(channel);
        entity.setTitle(title);
        entity.setContent(content);
        entity.setReferenceLoanId(request.referenceLoanId());
        entity.setDedupKey(normalizedDedupKey);
        entity.setStatus(NotificationStatus.PENDING);
        entity.setErrorMessage(null);

        if (channel.includesEmail()) {
            if (normalizedEmail == null) {
                entity.setStatus(NotificationStatus.FAILED);
                entity.setErrorMessage("Recipient email is required for channel " + channel);
                log.warn("Cannot send email for patronId={}, type={}: recipientEmail is missing",
                        request.patronId(), request.type());
            } else {
                try {
                    String htmlBody = emailTemplateService.renderEmailHtml(request, title);
                    emailSenderService.sendHtmlEmail(normalizedEmail, title, htmlBody);
                    entity.setStatus(NotificationStatus.SENT);
                    entity.setSentAt(OffsetDateTime.now(TimeConstants.VN_ZONE));
                    entity.setErrorMessage(null);
                } catch (Exception ex) {
                    log.warn("Best-effort email dispatch failed for patronId={}, email={}, type={}: {}",
                            request.patronId(), normalizedEmail, request.type(), ex.getMessage());
                    entity.setStatus(NotificationStatus.FAILED);
                    entity.setErrorMessage(truncate(ex.getMessage(), MAX_ERROR_MESSAGE_LENGTH));
                }
            }
        } else {
            entity.setStatus(NotificationStatus.SENT);
            entity.setSentAt(OffsetDateTime.now(TimeConstants.VN_ZONE));
        }

        try {
            Notification saved = notificationRepository.save(entity);
            return NotificationResponse.from(saved, false);
        } catch (DataIntegrityViolationException ex) {
            if (normalizedDedupKey != null) {
                Optional<Notification> concurrent = notificationRepository.findByDedupKey(normalizedDedupKey);
                if (concurrent.isPresent()) {
                    log.info("Resolved concurrent duplicate notification for dedupKey={}", normalizedDedupKey);
                    return NotificationResponse.from(concurrent.get(), true);
                }
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public InboxResponse getInbox(
            Long patronId,
            Boolean isRead,
            NotificationType type,
            int page,
            int size,
            UserPrincipal principal) {
        enforcePatronOwnership(patronId, principal);

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                clampPageSize(size),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );

        Specification<Notification> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("patronId"), patronId));
            predicates.add(root.get("channel").in(IN_APP_CHANNELS));
            if (isRead != null) {
                predicates.add(cb.equal(root.get("read"), isRead));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<NotificationResponse> resultPage = notificationRepository.findAll(spec, pageable)
                .map(NotificationResponse::from);
        long unreadCount = notificationRepository.countByPatronIdAndChannelInAndReadFalse(patronId, IN_APP_CHANNELS);
        return InboxResponse.of(PagedResponse.from(resultPage), unreadCount);
    }

    @Transactional
    public NotificationResponse markAsRead(Long notificationId, UserPrincipal principal) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found with id: " + notificationId
                ));

        enforcePatronOwnership(notification.getPatronId(), principal);

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public MarkAllReadResponse markAllAsRead(Long patronId, UserPrincipal principal) {
        enforcePatronOwnership(patronId, principal);
        int updated = notificationRepository.markAllAsReadByPatronId(patronId, IN_APP_CHANNELS);
        return new MarkAllReadResponse(patronId, updated);
    }

    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> getNotificationLogs(
            NotificationStatus status,
            NotificationType type,
            NotificationChannel channel,
            Long patronId,
            int page,
            int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                clampPageSize(size),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );

        Specification<Notification> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (channel != null) {
                predicates.add(cb.equal(root.get("channel"), channel));
            }
            if (patronId != null) {
                predicates.add(cb.equal(root.get("patronId"), patronId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<NotificationResponse> logsPage = notificationRepository.findAll(spec, pageable)
                .map(NotificationResponse::from);
        return PagedResponse.from(logsPage);
    }

    @Transactional(readOnly = true)
    public PagedResponse<JobExecutionLogResponse> getJobExecutionLogs(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampPageSize(size));
        Page<JobExecutionLogResponse> pageData = jobExecutionLogRepository
                .findAllByOrderByExecutedAtDesc(pageable)
                .map(JobExecutionLogResponse::from);
        return PagedResponse.from(pageData);
    }

    private void enforcePatronOwnership(Long targetPatronId, UserPrincipal principal) {
        if (principal != null && principal.isReader() && !principal.id().equals(targetPatronId)) {
            throw new ForbiddenAccessException(
                    "FORBIDDEN_PATRON_ACCESS",
                    "Readers are only permitted to access their own notifications"
            );
        }
    }

    private int clampPageSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, 100);
    }

    private String normalizeBlank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "Unknown mail delivery error";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}
