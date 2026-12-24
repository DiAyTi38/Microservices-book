export type FineStatus = 'UNPAID' | 'PAID' | 'WAIVED';
export type FineType = 'OVERDUE' | 'LOST_BOOK';
export type PaymentMethod = 'CASH' | 'VIETQR';
export type FineJobStatus = 'SUCCESS' | 'PARTIAL_SUCCESS' | 'FAILED';
export type FineJobTriggerType = 'SCHEDULED' | 'MANUAL';

export interface FineResponse {
  id: number;
  loanId: number;
  patronId: number;
  cardNumber: string;
  patronName: string;
  patronEmail: string;
  bookTitle: string;
  copyBarcode: string;
  dueDate: string;
  returnedDate: string | null;
  daysLate: number;
  dailyRate: number;
  replacementFee?: number;
  amount: number;
  fineType?: FineType;
  status: FineStatus;
  lastCalculatedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface UnpaidSummaryResponse {
  patronId: number;
  unpaidCount: number;
  totalUnpaidAmount: number;
}

export interface BatchPatronSummaryResponse {
  summaries: Record<string, number>;
}

export interface PayFineRequest {
  paymentMethod: PaymentMethod;
  referenceCode?: string;
}

export interface PayBatchFinesRequest {
  fineIds: number[];
  paymentMethod: PaymentMethod;
  referenceCode?: string;
}

export interface PayFineResponse {
  transactionId: number;
  fineId: number;
  loanId: number;
  patronId: number;
  cardNumber: string;
  amountPaid: number;
  paymentMethod: PaymentMethod;
  referenceCode: string | null;
  cashierUsername: string;
  paidAt: string;
  fineStatus: FineStatus;
  remainingUnpaidCount: number;
  cardUnlocked: boolean;
  unlockNote: string | null;
}

export interface PayBatchFinesResponse {
  transactionId: number;
  fineIds: number[];
  loanIds: number[];
  patronId: number;
  cardNumber: string;
  totalAmountPaid: number;
  paidCount: number;
  paymentMethod: PaymentMethod;
  referenceCode: string;
  cashierUsername: string;
  paidAt: string;
  remainingUnpaidCount: number;
  cardUnlocked: boolean;
  unlockNote: string | null;
}

export interface WaiveFineRequest {
  reason: string;
}

export interface WaiveFineResponse {
  fine: FineResponse;
  remainingUnpaidCount: number;
  cardUnlocked: boolean;
  unlockNote: string | null;
}

export interface FineJobExecutionLogResponse {
  id: number;
  jobName: string;
  triggerType: FineJobTriggerType;
  scannedCount: number;
  affectedCount: number;
  durationMs: number;
  status: FineJobStatus;
  message: string | null;
  executedAt: string;
}

export interface DashboardStatsResponse {
  totalUnpaidAmount: number;
  unpaidFineCount: number;
  delinquentPatronCount: number;
  totalCollectedToday: number;
  paymentsTodayCount: number;
  totalCollectedAllTime: number;
  waivedFineCount: number;
  lastScanJob: FineJobExecutionLogResponse | null;
}

export interface JobStatusResponse {
  jobName: string;
  cronExpression: string;
  timezone: string;
  running: boolean;
  lastExecution: FineJobExecutionLogResponse | null;
}
