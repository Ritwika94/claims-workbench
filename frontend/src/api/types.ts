// Mirrors backend Dtos.java. Kept hand-written and small; the OpenAPI spec at /v3/api-docs is the source of truth.
export type ClaimStatus =
  | 'NEW' | 'UNDER_REVIEW' | 'PENDING_INFO' | 'INVESTIGATION' | 'APPROVED' | 'DENIED' | 'SETTLED' | 'CLOSED';
export type ClaimType = 'MOTOR' | 'PROPERTY';
export type Priority = 'LOW' | 'NORMAL' | 'HIGH' | 'URGENT';
export type MessageStatus = 'QUEUED' | 'SENDING' | 'SENT' | 'FAILED';
export type DocumentCategory = 'PHOTO' | 'POLICE_REPORT' | 'ESTIMATE' | 'INVOICE' | 'CORRESPONDENCE' | 'OTHER';

export interface Adjuster { id: number; name: string; email: string; market: string; authorityLimit: number }
export interface Repairer { id: number; name: string; email: string; market: string; kind: ClaimType }

export interface ClaimSummary {
  id: number; claimNumber: string; type: ClaimType; status: ClaimStatus; priority: Priority;
  market: string; currency: string; claimantName: string; policyNumber: string;
  assignee: { id: number; name: string } | null;
  reserveAmount: number; paidAmount: number; outstandingExposure: number;
  reportedAt: string; lastActivityAt: string; attention: string[]; version: number;
}

export interface ClaimEvent {
  id: number; type: string; actor: string; fromStatus?: ClaimStatus; toStatus?: ClaimStatus;
  detail?: string; createdAt: string;
}
export interface ClaimDocument {
  id: number; fileName: string; contentType: string; sizeBytes: number; category: DocumentCategory;
  uploadedBy: string; uploadedAt: string;
}
export interface ClaimMessage {
  id: number; repairerId: number; repairerName: string; body: string; status: MessageStatus;
  attempts: number; lastError?: string; createdBy: string; createdAt: string; sentAt?: string;
}
export interface ClaimDetail {
  summary: ClaimSummary;
  policy: { policyNumber: string; holderName: string; product: ClaimType; currency: string; sumInsured: number; deductible: number; startDate: string; endDate: string };
  claimant: { fullName: string; email?: string; phone?: string };
  lossDate: string; lossLocation?: string; description: string;
  allowedTransitions: ClaimStatus[];
  events: ClaimEvent[]; documents: ClaimDocument[]; messages: ClaimMessage[];
}
export interface Page<T> { items: T[]; page: number; size: number; totalItems: number; totalPages: number }

export interface Dashboard {
  scope: 'ALL' | 'MINE'; openClaims: number; needsAttention: number;
  byStatus: Record<string, number>;
  exposure: { currency: string; openClaims: number; reserved: number; paid: number; outstanding: number }[];
  exposureByType: { type: string; currency: string; outstanding: number }[];
  asOf: string;
}

export interface ClaimFilters {
  status: ClaimStatus[]; type: ClaimType | ''; q: string; attention: boolean; assignee: 'me' | 'all' | 'unassigned';
  sort: 'lastActivityAt' | 'reportedAt' | 'reserveAmount'; dir: 'asc' | 'desc'; page: number;
}
