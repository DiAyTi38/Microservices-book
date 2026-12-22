package com.pandora.notification.service;

import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.enums.NotificationChannel;
import com.pandora.notification.enums.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EmailTemplateServiceTest {

    private EmailTemplateService emailTemplateService;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        emailTemplateService = new EmailTemplateService(engine);
    }

    @Test
    void rendersAllFiveTemplatesAndBuildsCleanPlainTextSummaries() {
        for (NotificationType type : NotificationType.values()) {
            SendNotificationRequest request = new SendNotificationRequest(
                    3L,
                    "reader2@pandora.local",
                    "Nguyễn Văn B",
                    type,
                    NotificationChannel.BOTH,
                    null,
                    null,
                    2L,
                    type.name() + ":LOAN_2",
                    Map.ofEntries(
                            Map.entry("bookTitle", "Clean Code"),
                            Map.entry("copyBarcode", "BC-0003"),
                            Map.entry("cardNumber", "PDR-2026-0002"),
                            Map.entry("loanDate", "2026-12-03"),
                            Map.entry("dueDate", "2026-12-17"),
                            Map.entry("newDueDate", "2026-12-31"),
                            Map.entry("renewalCount", 1),
                            Map.entry("daysLate", 9),
                            Map.entry("fineAmount", 45000L),
                            Map.entry("amountPaid", 45000L),
                            Map.entry("paymentMethod", "VIETQR"),
                            Map.entry("referenceCode", "VQR-20261215-01"),
                            Map.entry("cardUnlocked", true)
                    )
            );

            String title = emailTemplateService.resolveTitle(request);
            String plainText = emailTemplateService.buildInAppContent(request);
            String html = emailTemplateService.renderEmailHtml(request, title);

            assertThat(title).isNotBlank();
            assertThat(plainText).isNotBlank().doesNotContain("<html", "<table", "<script");
            assertThat(html).contains("<!DOCTYPE html>", "Nguyễn Văn B", "Clean Code");
            if (type == NotificationType.OVERDUE_LOCK_NOTICE || type == NotificationType.PAYMENT_RECEIPT) {
                assertThat(html).contains("45,000 VND");
            }
        }
    }

    @Test
    void handlesMissingOptionalVariablesWithoutFailing() {
        SendNotificationRequest minimal = new SendNotificationRequest(
                2L, "reader1@pandora.local", null,
                NotificationType.DUE_REMINDER, NotificationChannel.EMAIL,
                null, null, null, null, null
        );

        String title = emailTemplateService.resolveTitle(minimal);
        String html = emailTemplateService.renderEmailHtml(minimal, title);

        assertThat(title).contains("Pandora Library");
        assertThat(html).contains("Bạn đọc");
    }
}
