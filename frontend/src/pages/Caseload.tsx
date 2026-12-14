import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { ClaimFilters, ClaimStatus } from '../api/types';
import { useSession } from '../context';
import { ErrorBanner, Spinner, StatusBadge } from '../components/ui';
import { ago, ATTENTION_LABEL, money } from '../format';
import { NewClaimDialog } from '../components/NewClaimDialog';

const ALL_STATUSES: ClaimStatus[] = ['NEW', 'UNDER_REVIEW', 'PENDING_INFO', 'INVESTIGATION', 'APPROVED'];

export const defaultFilters: ClaimFilters = {
  status: [], type: '', q: '', attention: false, assignee: 'me', sort: 'lastActivityAt', dir: 'desc', page: 0,
};

export function CaseloadPage({ filters, setFilters, onOpen }: {
  filters: ClaimFilters; setFilters: (f: ClaimFilters) => void; onOpen: (id: number) => void;
}) {
  const { me } = useSession();
  const [creating, setCreating] = useState(false);
  const q = useQuery({
    queryKey: ['claims', filters, me.id],
    queryFn: () => api.claims(filters, me.id),
    placeholderData: keepPreviousData,   // keep the old rows visible while a refetch is in flight (no flicker)
    refetchInterval: 20_000,
  });
  const set = (patch: Partial<ClaimFilters>) => setFilters({ ...filters, page: 0, ...patch });
  const toggleStatus = (s: ClaimStatus) =>
    set({ status: filters.status.includes(s) ? filters.status.filter((x) => x !== s) : [...filters.status, s] });

  return (
    <section>
      <div className="toolbar">
        <input type="search" placeholder="Search claim #, claimant, policy…" aria-label="Search claims"
               value={filters.q} onChange={(e) => set({ q: e.target.value })} />
        <select aria-label="Assignee" value={filters.assignee} onChange={(e) => set({ assignee: e.target.value as ClaimFilters['assignee'] })}>
          <option value="me">My claims</option><option value="all">Everyone</option><option value="unassigned">Unassigned</option>
        </select>
        <select aria-label="Type" value={filters.type} onChange={(e) => set({ type: e.target.value as ClaimFilters['type'] })}>
          <option value="">All types</option><option value="MOTOR">Motor</option><option value="PROPERTY">Property</option>
        </select>
        <label className="check"><input type="checkbox" checked={filters.attention} onChange={(e) => set({ attention: e.target.checked })} /> Needs attention</label>
        <button className="primary" onClick={() => setCreating(true)}>+ New claim</button>
      </div>
      <div className="chips" role="group" aria-label="Status filter">
        {ALL_STATUSES.map((s) => (
          <button key={s} className={'chip' + (filters.status.includes(s) ? ' on' : '')} aria-pressed={filters.status.includes(s)}
                  onClick={() => toggleStatus(s)}>{s.replace('_', ' ').toLowerCase()}</button>
        ))}
        <span className="spacer" />
        <label>Sort&nbsp;
          <select value={filters.sort} onChange={(e) => set({ sort: e.target.value as ClaimFilters['sort'] })}>
            <option value="lastActivityAt">Last activity</option><option value="reportedAt">Reported</option><option value="reserveAmount">Reserve</option>
          </select>
        </label>
        <button className="link" onClick={() => set({ dir: filters.dir === 'desc' ? 'asc' : 'desc' })}>{filters.dir === 'desc' ? '↓ newest/highest' : '↑ oldest/lowest'}</button>
      </div>

      {q.isError && <ErrorBanner error={q.error} onRetry={() => q.refetch()} />}
      {!q.data ? <Spinner /> : (
        <>
          <table className="table clickable">
            <thead><tr><th>Claim</th><th>Claimant</th><th>Status</th><th>Assignee</th><th className="num">Outstanding</th><th>Activity</th><th>Flags</th></tr></thead>
            <tbody>
              {q.data.items.map((c) => (
                <tr key={c.id} tabIndex={0} onClick={() => onOpen(c.id)} onKeyDown={(e) => e.key === 'Enter' && onOpen(c.id)}>
                  <td><b>{c.claimNumber}</b><div className="muted small">{c.type.toLowerCase()} · {c.market} · {c.priority.toLowerCase()}</div></td>
                  <td>{c.claimantName}<div className="muted small">{c.policyNumber}</div></td>
                  <td><StatusBadge status={c.status} /></td>
                  <td>{c.assignee?.name ?? <span className="muted">Unassigned</span>}</td>
                  <td className="num">{c.outstandingExposure > 0 ? money(c.outstandingExposure, c.currency) : '—'}</td>
                  <td title={c.lastActivityAt}>{ago(c.lastActivityAt)}</td>
                  <td>{c.attention.map((a) => <span key={a} className="flag" title={ATTENTION_LABEL[a]}>⚠ {ATTENTION_LABEL[a] ?? a}</span>)}</td>
                </tr>
              ))}
              {q.data.items.length === 0 && <tr><td colSpan={7} className="muted center">No claims match these filters.</td></tr>}
            </tbody>
          </table>
          <div className="pager">
            <span className="muted">{q.data.totalItems} claims</span>
            <button disabled={filters.page === 0} onClick={() => setFilters({ ...filters, page: filters.page - 1 })}>‹ Prev</button>
            <span>Page {q.data.totalPages === 0 ? 0 : filters.page + 1} / {q.data.totalPages}</span>
            <button disabled={filters.page + 1 >= q.data.totalPages} onClick={() => setFilters({ ...filters, page: filters.page + 1 })}>Next ›</button>
          </div>
        </>
      )}
      {creating && <NewClaimDialog onClose={() => setCreating(false)} onCreated={(id) => { setCreating(false); onOpen(id); }} />}
    </section>
  );
}
