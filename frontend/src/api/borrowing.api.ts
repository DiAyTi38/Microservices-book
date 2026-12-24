import { apiClient } from '@/lib/api-client';
import type { PagedResponse } from '@/types/common';
import type {
  CheckinRequest,
  CheckinResponse,
  CheckoutRequest,
  LoanResponse,
  LoanStatus,
  PatronLoanSummaryResponse,
  ReportLostRequest,
  ReportLostResponse,
} from '@/types/borrowing';

export const borrowingApi = {
  checkout: async (payload: CheckoutRequest) => {
    const { data } = await apiClient.post<LoanResponse>('/api/circulation/checkout', payload);
    return data;
  },

  checkin: async (payload: CheckinRequest) => {
    const { data } = await apiClient.post<CheckinResponse>('/api/circulation/checkin', payload);
    return data;
  },

  reportLost: async (loanId: number, payload: ReportLostRequest) => {
    const { data } = await apiClient.post<ReportLostResponse>(
      `/api/circulation/${loanId}/lost`,
      payload,
    );
    return data;
  },

  renewLoan: async (loanId: number) => {
    const { data } = await apiClient.post<LoanResponse>(`/api/loans/${loanId}/renew`);
    return data;
  },

  getPatronLoans: async (
    patronId: number,
    params?: { status?: LoanStatus; page?: number; size?: number },
  ) => {
    const { data } = await apiClient.get<PagedResponse<LoanResponse>>(
      `/api/loans/patron/${patronId}`,
      {
        params: {
          status: params?.status,
          page: params?.page ?? 0,
          size: params?.size ?? 20,
        },
      },
    );
    return data;
  },

  getPatronLoanSummary: async (patronId: number) => {
    const { data } = await apiClient.get<PatronLoanSummaryResponse>(
      `/api/loans/patron/${patronId}/summary`,
    );
    return data;
  },

  getActiveLoanByCopyBarcode: async (barcode: string) => {
    const { data } = await apiClient.get<LoanResponse>(
      `/api/loans/by-copy/${encodeURIComponent(barcode.trim())}`,
    );
    return data;
  },

  searchLoans: async (params?: {
    cardNumber?: string;
    status?: LoanStatus;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PagedResponse<LoanResponse>>('/api/loans', {
      params: {
        cardNumber: params?.cardNumber?.trim() || undefined,
        status: params?.status,
        page: params?.page ?? 0,
        size: params?.size ?? 20,
      },
    });
    return data;
  },
};
