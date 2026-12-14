import type { ReactNode } from 'react';
import { ApiError } from '../api/client';
import type { ClaimStatus } from '../api/types';
import { STATUS_LABEL } from '../format';

export function StatusBadge({ status }: { status: ClaimStatus }) {
  return <span className={`badge status-${status.toLowerCase()}`}>{STATUS_LABEL[status]}</span>;
}

export function ErrorBanner({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  if (!error) return null;
  const e = error instanceof ApiError ? error : null;
  const message = e ? e.message : 'Something went wrong.';
  return (
    <div role="alert" className="banner banner-error">
      <span>{message}</span>
      {e?.fields && (
        <ul>{Object.entries(e.fields).map(([f, m]) => <li key={f}><b>{f}</b>: {m}</li>)}</ul>
      )}
      {onRetry && <button className="link" onClick={onRetry}>Try again</button>}
    </div>
  );
}

export function Spinner({ label = 'Loading…' }: { label?: string }) {
  return <p className="muted" role="status">{label}</p>;
}

export function Field({ label, children }: { label: string; children: ReactNode }) {
  return <label className="field"><span>{label}</span>{children}</label>;
}

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  return (
    <div className="modal-backdrop" onMouseDown={onClose}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title} onMouseDown={(e) => e.stopPropagation()}>
        <header><h2>{title}</h2><button className="icon" aria-label="Close" onClick={onClose}>×</button></header>
        {children}
      </div>
    </div>
  );
}
