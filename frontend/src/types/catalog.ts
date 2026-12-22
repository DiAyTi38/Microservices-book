export type CopyStatus = 'AVAILABLE' | 'BORROWED' | 'HELD' | 'MAINTENANCE' | 'LOST';

export interface BookResponse {
  id: number;
  isbn: string;
  title: string;
  subtitle: string | null;
  authorId: number;
  authorName: string;
  categoryId: number;
  categoryName: string;
  categorySlug: string;
  publisher: string | null;
  publishedYear: number | null;
  ddcCode: string;
  shelfLocation: string;
  description: string | null;
  coverImageUrl: string | null;
  featured: boolean;
  totalCopies: number;
  availableCopies: number;
  borrowedCopies: number;
  heldCopies: number;
  reservable: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface BookCopyResponse {
  copyId: number;
  barcode: string;
  bookId: number;
  isbn: string;
  title: string;
  status: CopyStatus;
  shelfLocation: string;
  conditionNote: string | null;
  acquiredDate: string | null;
  updatedAt: string;
}

export interface CopyDetailResponse {
  copyId: number;
  barcode: string;
  bookId: number;
  isbn: string;
  title: string;
  status: CopyStatus;
  shelfLocation: string;
}

export interface CatalogStatsResponse {
  totalTitles: number;
  totalCopies: number;
  availableCopies: number;
  borrowedCopies: number;
  heldCopies: number;
  maintenanceCopies: number;
  lostCopies: number;
  outOfStockTitles: number;
}

export interface AuthorResponse {
  id: number;
  name: string;
  nationality: string | null;
  biography: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CategoryResponse {
  id: number;
  name: string;
  slug: string;
  ddcPrefix: string | null;
  description: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateBookRequest {
  isbn: string;
  title: string;
  subtitle?: string;
  authorId: number;
  categoryId: number;
  publisher?: string;
  publishedYear?: number;
  ddcCode: string;
  shelfLocation: string;
  description?: string;
  coverImageUrl?: string;
  featured?: boolean;
  initialCopies?: number;
}

export interface UpdateBookRequest {
  isbn: string;
  title: string;
  subtitle?: string;
  authorId: number;
  categoryId: number;
  publisher?: string;
  publishedYear?: number;
  ddcCode: string;
  shelfLocation: string;
  description?: string;
  coverImageUrl?: string;
  featured?: boolean;
}

export interface CreateCopyRequest {
  barcode: string;
  shelfLocation?: string;
  conditionNote?: string;
}

export interface UpdateCopyStatusRequest {
  expectedCurrentStatus?: CopyStatus;
  newStatus: CopyStatus;
}

export interface CreateAuthorRequest {
  name: string;
  nationality?: string;
  biography?: string;
}

export interface CreateCategoryRequest {
  name: string;
  slug?: string;
  ddcPrefix?: string;
  description?: string;
}
