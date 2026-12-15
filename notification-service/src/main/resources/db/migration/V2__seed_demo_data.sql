-- Historical seed notifications aligned with S1-S4 demo IDs.
-- Intentionally does NOT seed a DUE_REMINDER for loan_id=2 (reader2, due in 2 days)
-- so "Trigger Run Now" dispatches a fresh email to Mailpit during live demo.

INSERT INTO notifications (
    id, patron_id, recipient_email, type, channel, title, content,
    reference_loan_id, dedup_key, status, is_read, error_message, sent_at, created_at
) VALUES
(
    1,
    2,
    'reader1@pandora.local',
    'LOAN_CHECKOUT',
    'BOTH',
    'Xác nhận mượn sách thành công — Effective Java (3rd Edition)',
    'Bạn đã mượn thành công cuốn "Effective Java (3rd Edition)" (Mã bản sao: BC-0001). Vui lòng hoàn trả đúng hạn hoặc gia hạn trực tuyến trước khi quá hạn.',
    1,
    'LOAN_CHECKOUT:LOAN_1',
    'SENT',
    TRUE,
    NULL,
    NOW() - INTERVAL '5 days',
    NOW() - INTERVAL '5 days'
),
(
    2,
    4,
    'reader3@pandora.local',
    'DUE_REMINDER',
    'BOTH',
    'Nhắc hạn trả sách sau 2 ngày — Design Patterns (GoF)',
    'Cuốn "Design Patterns (GoF)" (Mã bản sao: BC-0007) sắp đến hạn trả sau 2 ngày. Quầy lưu hành mở cửa đến 22:00 hằng ngày.',
    3,
    'DUE_REMINDER:LOAN_3:SEED',
    'SENT',
    TRUE,
    NULL,
    NOW() - INTERVAL '4 days',
    NOW() - INTERVAL '4 days'
),
(
    3,
    5,
    'reader4@pandora.local',
    'OVERDUE_LOCK_NOTICE',
    'BOTH',
    'Cảnh báo quá hạn & tạm khóa thẻ PDR-2026-0004',
    'Phiếu mượn cuốn "Designing Data-Intensive Applications" (Mã bản sao: BC-0005) đã quá thời gian ân hạn 3 ngày (hiện trễ 9 ngày, phí phạt 45,000 VND). Thẻ PDR-2026-0004 đã bị tạm khóa; vui lòng hoàn trả sách và thanh toán phí phạt tại quầy để mở khóa thẻ.',
    4,
    'OVERDUE_LOCK:LOAN_4',
    'SENT',
    FALSE,
    NULL,
    NOW() - INTERVAL '5 days',
    NOW() - INTERVAL '5 days'
);

INSERT INTO job_execution_logs (
    id, job_name, trigger_type, scanned_count, affected_count, duration_ms, status, message, executed_at
) VALUES
(
    1,
    'DUE_DATE_REMINDER_DISPATCHER',
    'SCHEDULED',
    1,
    1,
    142,
    'SUCCESS',
    'Scanned 1 due-soon loan(s): 1 sent, 0 skipped, 0 failed.',
    NOW() - INTERVAL '1 day'
);

SELECT setval(pg_get_serial_sequence('notifications', 'id'), COALESCE((SELECT MAX(id) FROM notifications), 1));
SELECT setval(pg_get_serial_sequence('job_execution_logs', 'id'), COALESCE((SELECT MAX(id) FROM job_execution_logs), 1));
