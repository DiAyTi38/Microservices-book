export interface PagedResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiErrorResponse {
  timestamp?: string;
  status: number;
  errorCode: string;
  message: string;
  path?: string;
  validationErrors?: Record<string, string> | null;
}
