export type RoleName = 'READER' | 'LIBRARIAN' | 'ADMIN';
export type CardStatus = 'ACTIVE' | 'LOCKED' | 'EXPIRED';

export interface LoginRequest {
  username: string;
  password: string;
}

export interface RegisterRequest {
  username: string;
  password: string;
  fullName: string;
  email: string;
  phone?: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  userId: number;
  username: string;
  fullName: string;
  email: string;
  role: RoleName;
  cardNumber: string | null;
}

export interface PatronSummaryResponse {
  patronId: number;
  username: string;
  fullName: string;
  email: string;
  phone: string | null;
  cardNumber: string | null;
  cardStatus: CardStatus | null;
  issuedDate: string | null;
  expiryDate: string | null;
  lockReason: string | null;
}

export interface PatronStatsResponse {
  totalPatrons: number;
  activeCards: number;
  lockedCards: number;
  expiredCards: number;
}

export interface CardValidationResponse {
  valid: boolean;
  cardNumber: string;
  patronId: number;
  fullName: string;
  username: string;
  email: string;
  status: CardStatus;
  issuedDate: string;
  expiryDate: string;
  lockReason: string | null;
}

export interface CardResponse {
  id: number;
  cardNumber: string;
  patronId: number;
  fullName: string;
  email: string;
  status: CardStatus;
  issuedDate: string;
  expiryDate: string;
  lockReason: string | null;
  updatedAt: string;
}

export interface IssueCardRequest {
  userId: number;
  validityMonths?: number;
}

export interface UpdateCardStatusRequest {
  status: CardStatus;
  lockReason?: string | null;
}

export interface RenewCardRequest {
  validityMonths?: number;
}

export interface UpdateMyProfileRequest {
  fullName: string;
  email: string;
  phone?: string | null;
}
