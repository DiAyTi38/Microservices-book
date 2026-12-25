import { apiClient } from '@/lib/api-client';
import type { PagedResponse } from '@/types/common';
import type {
  AuthResponse,
  CardResponse,
  CardStatus,
  CardValidationResponse,
  IssueCardRequest,
  LoginRequest,
  PatronStatsResponse,
  PatronSummaryResponse,
  RegisterRequest,
  RenewCardRequest,
  UpdateCardStatusRequest,
  UpdateMyProfileRequest,
} from '@/types/identity';

export const identityApi = {
  login: async (payload: LoginRequest) => {
    const { data } = await apiClient.post<AuthResponse>('/api/auth/login', payload);
    return data;
  },

  register: async (payload: RegisterRequest) => {
    const { data } = await apiClient.post<AuthResponse>('/api/auth/register', payload);
    return data;
  },

  getMyProfile: async () => {
    const { data } = await apiClient.get<PatronSummaryResponse>('/api/patrons/me');
    return data;
  },

  updateMyProfile: async (payload: UpdateMyProfileRequest) => {
    const { data } = await apiClient.put<PatronSummaryResponse>('/api/patrons/me', payload);
    return data;
  },

  getPatrons: async (params: {
    status?: CardStatus | '';
    keyword?: string;
    page?: number;
    size?: number;
  }) => {
    const query: Record<string, string | number> = {
      page: params.page ?? 0,
      size: params.size ?? 10,
    };
    if (params.status) query.status = params.status;
    if (params.keyword?.trim()) query.keyword = params.keyword.trim();
    const { data } = await apiClient.get<PagedResponse<PatronSummaryResponse>>('/api/patrons', {
      params: query,
    });
    return data;
  },

  getPatronStats: async () => {
    const { data } = await apiClient.get<PatronStatsResponse>('/api/patrons/stats');
    return data;
  },

  getPatronById: async (id: number) => {
    const { data } = await apiClient.get<PatronSummaryResponse>(`/api/patrons/${id}`);
    return data;
  },

  issueCard: async (payload: IssueCardRequest) => {
    const { data } = await apiClient.post<CardResponse>('/api/cards/issue', payload);
    return data;
  },

  validateCard: async (cardNo: string) => {
    const { data } = await apiClient.get<CardValidationResponse>(
      `/api/cards/${encodeURIComponent(cardNo.trim())}/validate`,
    );
    return data;
  },

  updateCardStatus: async (cardNo: string, payload: UpdateCardStatusRequest) => {
    const { data } = await apiClient.patch<CardResponse>(
      `/api/cards/${encodeURIComponent(cardNo.trim())}/status`,
      payload,
    );
    return data;
  },

  renewCard: async (cardNo: string, payload: RenewCardRequest) => {
    const { data } = await apiClient.post<CardResponse>(
      `/api/cards/${encodeURIComponent(cardNo.trim())}/renew`,
      payload,
    );
    return data;
  },
};
