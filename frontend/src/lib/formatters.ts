import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export function formatVnd(amount: number | null | undefined): string {
  const value = typeof amount === 'number' && !Number.isNaN(amount) ? amount : 0;
  return `${new Intl.NumberFormat('vi-VN').format(value)} đ`;
}

export function formatDate(dateStr: string | null | undefined): string {
  if (!dateStr) return '—';
  // Xử lý LocalDate YYYY-MM-DD an toàn múi giờ
  if (/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    const [y, m, d] = dateStr.split('-');
    return `${d}/${m}/${y}`;
  }
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return dateStr;
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(date);
}

export function formatDateTime(dateStr: string | null | undefined): string {
  if (!dateStr) return '—';
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return dateStr;
  return new Intl.DateTimeFormat('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(date);
}

export function formatTimeOnly(dateStr: string | null | undefined): string {
  if (!dateStr) return '—';
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return dateStr;
  return new Intl.DateTimeFormat('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(date);
}

export function calculateLoanProgress(loanDate: string, dueDate: string): {
  elapsedDays: number;
  totalDays: number;
  remainingDays: number;
  percent: number;
} {
  const start = new Date(`${loanDate}T00:00:00+07:00`).getTime();
  const end = new Date(`${dueDate}T00:00:00+07:00`).getTime();
  const today = new Date();
  const todayMidnight = new Date(
    today.getFullYear(),
    today.getMonth(),
    today.getDate(),
  ).getTime();

  const msPerDay = 86_400_000;
  const totalDays = Math.max(1, Math.round((end - start) / msPerDay));
  const elapsedDays = Math.max(0, Math.round((todayMidnight - start) / msPerDay));
  const remainingDays = Math.round((end - todayMidnight) / msPerDay);
  const percent = Math.min(100, Math.max(4, Math.round((elapsedDays / totalDays) * 100)));

  return { elapsedDays, totalDays, remainingDays, percent };
}

export function getInitials(fullName: string | null | undefined): string {
  if (!fullName) return 'PL';
  const parts = fullName.trim().split(/\s+/);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export function exportCsvFile(filename: string, headers: string[], rows: (string | number | null | undefined)[][]) {
  const escapeCell = (cell: string | number | null | undefined) => {
    const str = cell == null ? '' : String(cell);
    if (/[",\n]/.test(str)) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  };
  const csvContent =
    '\uFEFF' +
    [headers.map(escapeCell).join(','), ...rows.map((r) => r.map(escapeCell).join(','))].join('\n');
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
