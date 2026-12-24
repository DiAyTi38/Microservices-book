export type LoanStatus = 'ACTIVE' | 'RETURNED' | 'LOST';
export type LoanEffectiveState = 'ON_TIME' | 'GRACE' | 'OVERDUE' | 'RETURNED' | 'LOST';

export interface LoanResponse {
  id: number;
  patronId: number;
  cardNumber: string;
  patronName: string;
  patronEmail: string;
  bookId: number;
  copyBarcode: string;
  bookTitle: string;
  status: LoanStatus;
  effectiveState: LoanEffectiveState;
  loanDate: string;
  dueDate: string;
  returnedAt: string | null;
  renewalCount: number;
  maxRenewals: number;
  daysLate: number;
  estimatedFineAmount: number;
  canRenew: boolean;
  librarianUsername: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PatronLoanSummaryResponse {
  patronId: number;
  activeLoansCount: number;
  maxActiveLoans: number;
  nearestDueDate: string | null;
  daysUntilNearestDue: number | null;
  graceCount: number;
  overdueCount: number;
}

export interface SettleReturnResponse {
  fineId: number | null;
  loanId: number;
  daysLate: number;
  amount: number;
  status: string;
}

export interface CheckinResponse {
  loan: LoanResponse;
  daysLate: number;
  effectiveStateBeforeReturn: LoanEffectiveState;
  fineIncurred: boolean;
  fineSettlement: SettleReturnResponse | null;
}

export interface CheckoutRequest {
  cardNumber: string;
  copyBarcode: string;
}

export interface CheckinRequest {
  copyBarcode: string;
}

export interface ReportLostRequest {
  replacementFee: number;
}

export interface ReportLostResponse {
  loan: LoanResponse;
  daysLate: number;
  effectiveStateBeforeLost: LoanEffectiveState;
  overdueFineAmount: number;
  replacementFee: number;
  totalFineAmount: number;
  fineIncurred: boolean;
  fineSettlement: SettleReturnResponse | null;
}
