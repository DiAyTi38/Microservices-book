import axios, { AxiosError } from 'axios';
import type { ApiErrorResponse } from '@/types/common';

export const AUTH_STORAGE_KEY = 'pandora_auth_session';

const API_MODE = import.meta.env.VITE_API_MODE || 'proxy';

const SERVICE_BASE_URLS = {
  identity: import.meta.env.VITE_IDENTITY_URL || 'http://localhost:8081',
  catalog: import.meta.env.VITE_CATALOG_URL || 'http://localhost:8082',
  borrowing: import.meta.env.VITE_BORROWING_URL || 'http://localhost:8083',
  fine: import.meta.env.VITE_FINE_URL || 'http://localhost:8084',
  notification: import.meta.env.VITE_NOTIFICATION_URL || 'http://localhost:8085',
} as const;

export const MAILPIT_URL = import.meta.env.VITE_MAILPIT_URL || 'http://localhost:8025';

function resolveBaseUrl(url?: string): string {
  if (API_MODE !== 'direct' || !url) {
    return '';
  }
  if (
    url.startsWith('/api/books') ||
    url.startsWith('/api/copies') ||
    url.startsWith('/api/authors') ||
    url.startsWith('/api/categories')
  ) {
    return SERVICE_BASE_URLS.catalog;
  }
  if (url.startsWith('/api/auth/') || url.startsWith('/api/patrons') || url.startsWith('/api/cards')) {
    return SERVICE_BASE_URLS.identity;
  }
  if (url.startsWith('/api/circulation') || url.startsWith('/api/loans')) {
    return SERVICE_BASE_URLS.borrowing;
  }
  if (url.startsWith('/api/fines')) {
    return SERVICE_BASE_URLS.fine;
  }
  if (url.startsWith('/api/notifications')) {
    return SERVICE_BASE_URLS.notification;
  }
  return '';
}

export function getStoredToken(): string | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as { accessToken?: string };
    return parsed.accessToken ?? null;
  } catch {
    return null;
  }
}

export const apiClient = axios.create({
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const base = resolveBaseUrl(config.url);
  if (base) {
    config.baseURL = base;
  }

  const requestUrl = config.url || '';
  const isAuthEndpoint =
    requestUrl.includes('/api/auth/login') || requestUrl.includes('/api/auth/register');

  const token = getStoredToken();
  if (token && !isAuthEndpoint && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let unauthorizedHandler: (() => void) | null = null;

export function registerUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler;
}

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorResponse>) => {
    const status = error.response?.status;
    const requestUrl = error.config?.url || '';
    const isAuthEndpoint =
      requestUrl.includes('/api/auth/login') || requestUrl.includes('/api/auth/register');

    if (status === 401 && !isAuthEndpoint && unauthorizedHandler) {
      unauthorizedHandler();
    }
    return Promise.reject(error);
  },
);
