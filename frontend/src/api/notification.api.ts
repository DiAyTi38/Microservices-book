import { apiClient } from '@/lib/api-client';
import type { PagedResponse } from '@/types/common';
import type {
  DueReminderJobRunResponse,
  InboxResponse,
  MarkAllReadResponse,
  NotificationChannel,
  NotificationJobLogResponse,
  NotificationResponse,
  NotificationStatus,
  NotificationType,
} from '@/types/notification';

export const notificationApi = {
  getInbox: async (patronId: number, page = 0, size = 20) => {
    const { data } = await apiClient.get<InboxResponse>(`/api/notifications/inbox/${patronId}`, {
      params: { page, size },
    });
    return data;
  },

  markAsRead: async (notificationId: number) => {
    const { data } = await apiClient.patch<NotificationResponse>(
      `/api/notifications/${notificationId}/read`,
    );
    return data;
  },

  markAllAsRead: async (patronId: number) => {
    const { data } = await apiClient.patch<MarkAllReadResponse>(
      `/api/notifications/inbox/${patronId}/read-all`,
    );
    return data;
  },

  triggerDueReminders: async () => {
    const { data } = await apiClient.post<DueReminderJobRunResponse>(
      '/api/notifications/jobs/due-reminders/run',
    );
    return data;
  },

  getLogs: async (params?: {
    status?: NotificationStatus | '';
    type?: NotificationType | '';
    channel?: NotificationChannel | '';
    patronId?: number;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PagedResponse<NotificationResponse>>(
      '/api/notifications/logs',
      {
        params: {
          status: params?.status || undefined,
          type: params?.type || undefined,
          channel: params?.channel || undefined,
          patronId: params?.patronId,
          page: params?.page ?? 0,
          size: params?.size ?? 10,
        },
      },
    );
    return data;
  },

  getJobExecutionLogs: async (page = 0, size = 10) => {
    const { data } = await apiClient.get<PagedResponse<NotificationJobLogResponse>>(
      '/api/notifications/logs/jobs',
      { params: { page, size } },
    );
    return data;
  },
};
