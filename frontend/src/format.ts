import type { ClaimStatus } from './api/types';

export function money(amount: number, currency: string): string {
  try {
    return new Intl.NumberFormat('en', { style: 'currency', currency, maximumFractionDigits: 0 }).format(amount);
  } catch {
    return `${currency} ${Math.round(amount).toLocaleString()}`;
  }
}

export function dateTime(iso: string): string {
  return new Date(iso).toLocaleString('en-GB', { dateStyle: 'medium', timeStyle: 'short' });
}

export function ago(iso: string, now = Date.now()): string {
  const mins = Math.max(0, Math.round((now - new Date(iso).getTime()) / 60000));
  if (mins < 60) return `${mins}m ago`;
  const hrs = Math.round(mins / 60);
  if (hrs < 48) return `${hrs}h ago`;
  return `${Math.round(hrs / 24)}d ago`;
}

export const STATUS_LABEL: Record<ClaimStatus, string> = {
  NEW: 'New', UNDER_REVIEW: 'Under review', PENDING_INFO: 'Pending info', INVESTIGATION: 'Investigation',
  APPROVED: 'Approved', DENIED: 'Denied', SETTLED: 'Settled', CLOSED: 'Closed',
};

export const ATTENTION_LABEL: Record<string, string> = {
  FIRST_CONTACT_OVERDUE: 'First contact overdue',
  STALE: 'No recent activity',
  UNASSIGNED_HIGH_PRIORITY: 'Unassigned & high priority',
  NO_RESERVE: 'No reserve set',
};

export function bytes(n: number): string {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(0)} KB`;
  return `${(n / 1024 / 1024).toFixed(1)} MB`;
}
