export const queryKeys = {
  patronsMe: ['patrons', 'me'] as const,
  patronsList: (params: Record<string, unknown>) => ['patrons', 'list', params] as const,
  patronsStats: ['patrons', 'stats'] as const,
  patronDetail: (id: number) => ['patrons', 'detail', id] as const,
  cardValidate: (cardNo: string) => ['cards', 'validate', cardNo] as const,

  categories: ['categories'] as const,
  authors: (keyword?: string) => ['authors', keyword ?? ''] as const,
  booksSearch: (params: Record<string, unknown>) => ['books', 'search', params] as const,
  booksFeatured: ['books', 'featured'] as const,
  booksStats: ['books', 'stats'] as const,
  bookDetail: (id: number) => ['books', 'detail', id] as const,
  bookCopies: (id: number) => ['books', 'copies', id] as const,
  copyByBarcode: (barcode: string) => ['copies', 'barcode', barcode] as const,

  patronLoans: (patronId: number, status?: string, page?: number) =>
    ['loans', 'patron', patronId, status ?? 'ALL', page ?? 0] as const,
  patronLoanSummary: (patronId: number) => ['loans', 'patron-summary', patronId] as const,
  loansSearch: (params: Record<string, unknown>) => ['loans', 'search', params] as const,

  patronFines: (patronId: number, status?: string) =>
    ['fines', 'patron', patronId, status ?? 'ALL'] as const,
  patronUnpaidSummary: (patronId: number) => ['fines', 'unpaid-summary', patronId] as const,
  batchPatronFines: (patronIds: number[]) => ['fines', 'batch', ...patronIds] as const,
  finesSearch: (params: Record<string, unknown>) => ['fines', 'search', params] as const,
  fineDashboardStats: ['fines', 'dashboard-stats'] as const,
  fineJobStatus: ['fines', 'jobs', 'status'] as const,
  fineJobLogs: (page: number) => ['fines', 'jobs', 'logs', page] as const,

  notificationInbox: (patronId: number, page = 0) => ['notifications', 'inbox', patronId, page] as const,
  notificationLogs: (params: Record<string, unknown>) => ['notifications', 'logs', params] as const,
  notificationJobLogs: (page: number) => ['notifications', 'job-logs', page] as const,
};
