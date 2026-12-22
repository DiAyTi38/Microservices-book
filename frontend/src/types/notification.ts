export type NotificationType =
  | 'LOAN_CHECKOUT'
  | 'LOAN_RENEWED'
  | 'DUE_REMINDER'
  | 'OVERDUE_LOCK_NOTICE'
  | 'PAYMENT_RECEIPT';

export type NotificationChannel = 'EMAIL' | 'IN_APP' | 'BOTH';
export type NotificationStatus = 'PENDING' | 'SENT' | 'FAILED';
export type NotificationJobStatus = 'SUCCESS' | 'PARTIAL_FAILURE' | 'FAILED';
export type NotificationJobTriggerType = 'SCHEDULED' | 'MANUAL';

export interface NotificationResponse {
  id: number;
  patronId: number;
  recipientEmail: string | null;
  type: NotificationType;
  channel: NotificationChannel;
  title: string;
  content: string;
  referenceLoanId: number | null;
  dedupKey: string | null;
  status: NotificationStatus;
  isRead: boolean;
  errorMessage: string | null;
  sentAt: string | null;
  createdAt: string;
  deduplicated: boolean;
}

export interface InboxResponse {
  items: NotificationResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

export interface MarkAllReadResponse {
  patronId: number;
  updatedCount: number;
}

export interface DueReminderJobRunResponse {
  jobLogId: number;
  jobName: string;
  triggerType: NotificationJobTriggerType;
  scannedCount: number;
  sentCount: number;
  skippedCount: number;
  failedCount: number;
  durationMs: number;
  status: NotificationJobStatus;
  message: string | null;
  executedAt: string;
}

export interface NotificationJobLogResponse {
  id: number;
  jobName: string;
  triggerType: NotificationJobTriggerType;
  scannedCount: number;
  affectedCount: number;
  durationMs: number;
  status: NotificationJobStatus;
  message: string | null;
  executedAt: string;
}
