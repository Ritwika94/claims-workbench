import type { ClaimDetail, ClaimFilters, ClaimSummary, Dashboard, Page, Adjuster, Repairer } from './types';

/** Problem+json from the backend (RFC 7807) with a stable machine-readable `code`. */
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public fields?: Record<string, string>,
    public currentVersion?: number,
  ) {
    super(message);
  }
  get isStale() { return this.status === 409 && this.code === 'STALE_VERSION'; }
}

let actorId: number | null = null;
export const setActor = (id: number | null) => { actorId = id; };

const TIMEOUT_MS = 15_000;

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (actorId != null) headers.set('X-Adjuster-Id', String(actorId));
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json');

  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), TIMEOUT_MS);
  let res: Response;
  try {
    res = await fetch(path, { ...init, headers, signal: ctrl.signal });
  } catch (e) {
    const aborted = e instanceof DOMException && e.name === 'AbortError';
    throw new ApiError(0, aborted ? 'TIMEOUT' : 'NETWORK',
      aborted ? 'The server took too long to respond.' : 'Could not reach the server. Check your connection.');
  } finally {
    clearTimeout(timer);
  }
  if (!res.ok) {
    let body: any = null;
    try { body = await res.json(); } catch { /* not json */ }
    throw new ApiError(res.status, body?.code ?? 'HTTP_' + res.status,
      body?.detail ?? `Request failed (${res.status}).`, body?.fields, body?.currentVersion);
  }
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T);
}

const json = (body: unknown) => JSON.stringify(body);

export function claimsQuery(f: ClaimFilters, myId: number | null): string {
  const p = new URLSearchParams();
  f.status.forEach((s) => p.append('status', s));
  if (f.type) p.set('type', f.type);
  if (f.q.trim()) p.set('q', f.q.trim());
  if (f.attention) p.set('attention', 'true');
  if (f.assignee === 'me' && myId != null) p.set('assigneeId', String(myId));
  if (f.assignee === 'unassigned') p.set('unassigned', 'true');
  p.set('sort', f.sort); p.set('dir', f.dir); p.set('page', String(f.page)); p.set('size', '25');
  return p.toString();
}

export const api = {
  adjusters: () => request<Adjuster[]>('/api/adjusters'),
  repairers: (market: string) => request<Repairer[]>(`/api/repairers?market=${encodeURIComponent(market)}`),
  dashboard: (adjusterId?: number) => request<Dashboard>('/api/dashboard' + (adjusterId ? `?adjusterId=${adjusterId}` : '')),
  claims: (f: ClaimFilters, myId: number | null) => request<Page<ClaimSummary>>('/api/claims?' + claimsQuery(f, myId)),
  claim: (id: number) => request<ClaimDetail>(`/api/claims/${id}`),
  createClaim: (body: unknown) => request<ClaimDetail>('/api/claims', { method: 'POST', body: json(body) }),
  transition: (id: number, body: { to: string; expectedVersion: number; reason?: string; settlementAmount?: number }) =>
    request<ClaimDetail>(`/api/claims/${id}/transition`, { method: 'POST', body: json(body) }),
  setReserve: (id: number, body: { amount: number; expectedVersion: number; reason: string }) =>
    request<ClaimDetail>(`/api/claims/${id}/reserve`, { method: 'PUT', body: json(body) }),
  assign: (id: number, body: { adjusterId: number; expectedVersion: number }) =>
    request<ClaimDetail>(`/api/claims/${id}/assignment`, { method: 'PUT', body: json(body) }),
  addNote: (id: number, text: string) =>
    request<ClaimDetail>(`/api/claims/${id}/notes`, { method: 'POST', body: json({ text }) }),
  sendMessage: (id: number, body: { repairerId: number; body: string }, idempotencyKey: string) =>
    request(`/api/claims/${id}/messages`, { method: 'POST', body: json(body), headers: { 'Idempotency-Key': idempotencyKey } }),
  retryMessage: (claimId: number, messageId: number) =>
    request(`/api/claims/${claimId}/messages/${messageId}/retry`, { method: 'POST' }),
  uploadDocument: (id: number, file: File, category: string) => {
    const fd = new FormData();
    fd.append('file', file); fd.append('category', category);
    return request(`/api/claims/${id}/documents`, { method: 'POST', body: fd });
  },
  documentUrl: (claimId: number, docId: number) => `/api/claims/${claimId}/documents/${docId}/content`,
};
