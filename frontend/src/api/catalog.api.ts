import { apiClient } from '@/lib/api-client';
import type { PagedResponse } from '@/types/common';
import type {
  AuthorResponse,
  BookCopyResponse,
  BookResponse,
  CatalogStatsResponse,
  CategoryResponse,
  CopyDetailResponse,
  CopyStatus,
  CreateAuthorRequest,
  CreateBookRequest,
  CreateCategoryRequest,
  CreateCopyRequest,
  UpdateBookRequest,
  UpdateCopyStatusRequest,
} from '@/types/catalog';

export const catalogApi = {
  searchBooks: async (params: {
    keyword?: string;
    categoryId?: number | null;
    featured?: boolean;
    availableOnly?: boolean;
    page?: number;
    size?: number;
    sortBy?: string;
    sortDir?: 'asc' | 'desc';
  }) => {
    const query: Record<string, string | number | boolean> = {
      page: params.page ?? 0,
      size: params.size ?? 20,
      sortBy: params.sortBy ?? 'id',
      sortDir: params.sortDir ?? 'asc',
    };
    if (params.keyword?.trim()) query.keyword = params.keyword.trim();
    if (params.categoryId) query.categoryId = params.categoryId;
    if (typeof params.featured === 'boolean') query.featured = params.featured;
    if (params.availableOnly) query.availableOnly = true;

    const { data } = await apiClient.get<PagedResponse<BookResponse>>('/api/books/search', {
      params: query,
    });
    return data;
  },

  getBookById: async (id: number) => {
    const { data } = await apiClient.get<BookResponse>(`/api/books/${id}`);
    return data;
  },

  getBookCopies: async (id: number) => {
    const { data } = await apiClient.get<BookCopyResponse[]>(`/api/books/${id}/copies`);
    return data;
  },

  getCatalogStats: async () => {
    const { data } = await apiClient.get<CatalogStatsResponse>('/api/books/stats');
    return data;
  },

  createBook: async (payload: CreateBookRequest) => {
    const { data } = await apiClient.post<BookResponse>('/api/books', payload);
    return data;
  },

  updateBook: async (id: number, payload: UpdateBookRequest) => {
    const { data } = await apiClient.put<BookResponse>(`/api/books/${id}`, payload);
    return data;
  },

  deleteBook: async (id: number) => {
    await apiClient.delete(`/api/books/${id}`);
  },

  addCopyToBook: async (bookId: number, payload: CreateCopyRequest) => {
    const { data } = await apiClient.post<BookCopyResponse>(`/api/books/${bookId}/copies`, payload);
    return data;
  },

  searchCopies: async (params: {
    bookId?: number;
    status?: CopyStatus;
    keyword?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PagedResponse<BookCopyResponse>>('/api/copies', {
      params,
    });
    return data;
  },

  getCopyByBarcode: async (barcode: string) => {
    const { data } = await apiClient.get<CopyDetailResponse>(
      `/api/copies/${encodeURIComponent(barcode.trim())}`,
    );
    return data;
  },

  updateCopyStatus: async (barcode: string, payload: UpdateCopyStatusRequest) => {
    const { data } = await apiClient.patch<CopyDetailResponse>(
      `/api/copies/${encodeURIComponent(barcode.trim())}/status`,
      payload,
    );
    return data;
  },

  listAuthors: async (keyword?: string, page = 0, size = 100) => {
    const { data } = await apiClient.get<PagedResponse<AuthorResponse>>('/api/authors', {
      params: { keyword: keyword || undefined, page, size },
    });
    return data;
  },

  createAuthor: async (payload: CreateAuthorRequest) => {
    const { data } = await apiClient.post<AuthorResponse>('/api/authors', payload);
    return data;
  },

  listCategories: async () => {
    const { data } = await apiClient.get<CategoryResponse[]>('/api/categories');
    return data;
  },

  createCategory: async (payload: CreateCategoryRequest) => {
    const { data } = await apiClient.post<CategoryResponse>('/api/categories', payload);
    return data;
  },
};
