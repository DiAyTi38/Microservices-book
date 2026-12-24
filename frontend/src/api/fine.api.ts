import { apiClient } from '@/lib/api-client';
import type { PagedResponse } from '@/types/common';
import type {
  BatchPatronSummaryResponse,
  DashboardStatsResponse,
  FineJobExecutionLogResponse,
  FineResponse,
  FineStatus,
  JobStatusResponse,
  PayBatchFinesRequest,
  PayBatchFinesResponse,
  PayFineRequest,
  PayFineResponse,
  UnpaidSummaryResponse,
  WaiveFineRequest,
  WaiveFineResponse,
} from '@/types/fine';

export const fineApi = {
  getPatronFines: async (patronId: number, status?: FineStatus) => {
    const { data } = await apiClient.get<FineResponse[]>(`/api/fines/patron/${patronId}`, {
      params: { status },
    });
    return data;
  },

  getPatronUnpaidSummary: async (patronId: number) => {
    const { data } = await apiClient.get<UnpaidSummaryResponse>(
      `/api/fines/patron/${patronId}/unpaid-summary`,
    );
    return data;
  },

  getBatchPatronSummaries: async (patronIds: number[]) => {
    if (patronIds.length === 0) {
      return { summaries: {} } as BatchPatronSummaryResponse;
    }
    const { data } = await apiClient.post<BatchPatronSummaryResponse>('/api/fines/patrons/summary', {
      patronIds,
    });
    return data;
  },

  searchFines: async (params?: {
    status?: FineStatus | '';
    patronId?: number;
    cardNumber?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PagedResponse<FineResponse>>('/api/fines', {
      params: {
        status: params?.status || undefined,
        patronId: params?.patronId,
        cardNumber: params?.cardNumber?.trim() || undefined,
        page: params?.page ?? 0,
        size: params?.size ?? 10,
      },
    });
    return data;
  },

  payFine: async (fineId: number, payload: PayFineRequest) => {
    const { data } = await apiClient.post<PayFineResponse>(`/api/fines/${fineId}/pay`, payload);
    return data;
  },

  payBatchFines: async (payload: PayBatchFinesRequest) => {
    const { data } = await apiClient.post<PayBatchFinesResponse>('/api/fines/pay-batch', payload);
    return data;
  },

  waiveFine: async (fineId: number, payload: WaiveFineRequest) => {
    const { data } = await apiClient.post<WaiveFineResponse>(`/api/fines/${fineId}/waive`, payload);
    return data;
  },

  getDashboardStats: async () => {
    const { data } = await apiClient.get<DashboardStatsResponse>('/api/fines/dashboard-stats');
    return data;
  },

  getJobStatus: async () => {
    const { data } = await apiClient.get<JobStatusResponse>('/api/fines/jobs/status');
    return data;
  },

  getJobLogs: async (page = 0, size = 10) => {
    const { data } = await apiClient.get<PagedResponse<FineJobExecutionLogResponse>>(
      '/api/fines/jobs/logs',
      { params: { page, size } },
    );
    return data;
  },

  triggerOverdueScan: async () => {
    const { data } = await apiClient.post<FineJobExecutionLogResponse>(
      '/api/fines/jobs/overdue-scan/trigger',
    );
    return data;
  },
};
