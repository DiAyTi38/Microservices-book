package com.pandora.notification.service;

import com.pandora.notification.dto.SendNotificationRequest;
import com.pandora.notification.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailTemplateService {

    private static final Locale US_LOCALE = Locale.US;

    private final TemplateEngine templateEngine;

    public String resolveTitle(SendNotificationRequest request) {
        if (request.title() != null && !request.title().isBlank()) {
            return request.title().trim();
        }
        Map<String, Object> vars = safeVars(request.templateVariables());
        String bookTitle = stringVar(vars, "bookTitle", null);
        String cardNumber = stringVar(vars, "cardNumber", null);

        return switch (request.type()) {
            case LOAN_CHECKOUT -> bookTitle != null
                    ? "Xác nhận mượn sách thành công — " + bookTitle
                    : "Xác nhận mượn sách thành công — Pandora Library";
            case LOAN_RENEWED -> bookTitle != null
                    ? "Gia hạn sách thành công — " + bookTitle
                    : "Gia hạn phiếu mượn thành công — Pandora Library";
            case DUE_REMINDER -> bookTitle != null
                    ? "Nhắc hạn trả sách sắp đến hạn — " + bookTitle
                    : "Nhắc hạn trả sách sắp đến hạn — Pandora Library";
            case OVERDUE_LOCK_NOTICE -> cardNumber != null
                    ? "Cảnh báo quá hạn & tạm khóa thẻ " + cardNumber
                    : "Cảnh báo quá hạn & tạm khóa thẻ bạn đọc — Pandora Library";
            case PAYMENT_RECEIPT -> "Biên lai thanh toán phí phạt — Pandora Library";
        };
    }

    public String buildInAppContent(SendNotificationRequest request) {
        if (request.content() != null && !request.content().isBlank()) {
            return request.content().trim();
        }

        Map<String, Object> vars = safeVars(request.templateVariables());
        String bookTitle = stringVar(vars, "bookTitle", "sách đã mượn");
        String copyBarcode = stringVar(vars, "copyBarcode", "N/A");
        String cardNumber = stringVar(vars, "cardNumber", "của bạn");
        String dueDate = stringVar(vars, "dueDate", "theo phiếu mượn");
        String newDueDate = stringVar(vars, "newDueDate", dueDate);

        return switch (request.type()) {
            case LOAN_CHECKOUT -> String.format(
                    "Bạn đã mượn thành công cuốn \"%s\" (Mã bản sao: %s). Hạn trả sách: %s.",
                    bookTitle, copyBarcode, dueDate);
            case LOAN_RENEWED -> String.format(
                    "Gia hạn trực tuyến thành công cuốn \"%s\" (Mã bản sao: %s). Hạn trả mới: %s.",
                    bookTitle, copyBarcode, newDueDate);
            case DUE_REMINDER -> String.format(
                    "Cuốn \"%s\" (Mã bản sao: %s) sẽ đến hạn trả vào ngày %s (còn %s ngày). Vui lòng hoàn trả trước 22:00 hoặc gia hạn trực tuyến.",
                    bookTitle, copyBarcode, dueDate, stringVar(vars, "daysRemaining", "2"));
            case OVERDUE_LOCK_NOTICE -> String.format(
                    "Phiếu mượn cuốn \"%s\" (Mã bản sao: %s) đã quá hạn %s ngày (phí phạt: %s). Thẻ %s đã bị tạm khóa; vui lòng trả sách và thanh toán phí phạt tại quầy để mở khóa thẻ.",
                    bookTitle, copyBarcode,
                    stringVar(vars, "daysLate", "4+"),
                    formatVnd(firstNonNull(vars.get("fineAmount"), vars.get("amount"))),
                    cardNumber);
            case PAYMENT_RECEIPT -> String.format(
                    "Đã xác nhận thanh toán %s qua %s cho cuốn \"%s\". %s",
                    formatVnd(firstNonNull(vars.get("amountPaid"), vars.get("amount"))),
                    stringVar(vars, "paymentMethod", "quầy thu ngân"),
                    bookTitle,
                    resolveCardStatusMessage(vars));
        };
    }

    public String renderEmailHtml(SendNotificationRequest request, String resolvedTitle) {
        Map<String, Object> vars = new HashMap<>(safeVars(request.templateVariables()));
        String recipientName = (request.recipientName() != null && !request.recipientName().isBlank())
                ? request.recipientName().trim()
                : stringVar(vars, "recipientName", "Bạn đọc");

        vars.put("title", resolvedTitle);
        vars.put("recipientName", recipientName);
        vars.putIfAbsent("bookTitle", "Không xác định");
        vars.putIfAbsent("copyBarcode", "N/A");
        vars.putIfAbsent("cardNumber", "N/A");
        vars.putIfAbsent("loanDate", "N/A");
        vars.putIfAbsent("dueDate", "N/A");
        vars.put("newDueDate", firstNonNull(vars.get("newDueDate"), vars.get("dueDate")));
        vars.putIfAbsent("renewalCount", "1");
        vars.putIfAbsent("daysRemaining", "2");
        vars.putIfAbsent("daysLate", "4");
        vars.put("fineAmountFormatted", formatVnd(firstNonNull(vars.get("fineAmount"), vars.get("amount"))));
        vars.put("amountPaidFormatted", formatVnd(firstNonNull(vars.get("amountPaid"), vars.get("amount"))));
        vars.putIfAbsent("paymentMethod", "CASH");
        vars.putIfAbsent("referenceCode", "N/A");
        vars.put("cardStatusMessage", resolveCardStatusMessage(vars));

        if (request.referenceLoanId() != null) {
            vars.putIfAbsent("loanId", request.referenceLoanId());
        }

        Context context = new Context(Locale.forLanguageTag("vi-VN"));
        context.setVariables(vars);
        return templateEngine.process(templateNameFor(request.type()), context);
    }

    private String templateNameFor(NotificationType type) {
        return switch (type) {
            case LOAN_CHECKOUT -> "email/loan-checkout";
            case LOAN_RENEWED -> "email/loan-renewed";
            case DUE_REMINDER -> "email/due-reminder";
            case OVERDUE_LOCK_NOTICE -> "email/overdue-lock-notice";
            case PAYMENT_RECEIPT -> "email/payment-receipt";
        };
    }

    private String resolveCardStatusMessage(Map<String, Object> vars) {
        Object unlocked = vars.get("cardUnlocked");
        String unlockNote = stringVar(vars, "unlockNote", null);
        if (Boolean.TRUE.equals(unlocked) || "true".equalsIgnoreCase(String.valueOf(unlocked))) {
            return "Thẻ bạn đọc đã được mở khóa (ACTIVE).";
        }
        if ("CARD_EXPIRED".equalsIgnoreCase(unlockNote)) {
            return "Thẻ bạn đọc đã hết hạn sử dụng — vui lòng liên hệ thủ thư để gia hạn thẻ.";
        }
        if ("MANUAL_LOCK_REMAINS".equalsIgnoreCase(unlockNote)) {
            return "Đã gỡ khóa phạt nhưng thẻ vẫn đang có khóa thủ công từ thủ thư — vui lòng liên hệ quầy để xác minh.";
        }
        if (Boolean.FALSE.equals(unlocked) || "false".equalsIgnoreCase(String.valueOf(unlocked))) {
            return "Thẻ bạn đọc vẫn đang tạm khóa (còn khoản phạt chưa thanh toán hoặc cần xác minh).";
        }
        return "Vui lòng kiểm tra trạng thái thẻ trên ứng dụng Pandora Library.";
    }

    private String formatVnd(Object value) {
        if (value == null) {
            return "0 VND";
        }
        try {
            long amount = (value instanceof Number n) ? n.longValue() : Long.parseLong(value.toString().trim());
            return NumberFormat.getNumberInstance(US_LOCALE).format(amount) + " VND";
        } catch (NumberFormatException ex) {
            return value.toString();
        }
    }

    private Map<String, Object> safeVars(Map<String, Object> vars) {
        return vars != null ? vars : Map.of();
    }

    private String stringVar(Map<String, Object> vars, String key, String defaultVal) {
        Object val = vars.get(key);
        if (val == null) {
            return defaultVal;
        }
        String text = val.toString().trim();
        return text.isEmpty() ? defaultVal : text;
    }

    private Object firstNonNull(Object first, Object second) {
        return first != null ? first : second;
    }
}
