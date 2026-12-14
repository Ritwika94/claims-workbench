import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, ApiError } from '../api/client';
import type { ClaimDetail, ClaimStatus, DocumentCategory } from '../api/types';
import { useSession } from '../context';
import { ErrorBanner, Field, Spinner, StatusBadge } from '../components/ui';
import { ATTENTION_LABEL, bytes, dateTime, money, STATUS_LABEL } from '../format';

type Tab = 'timeline' | 'documents' | 'messages';

export function ClaimDetailPage({ id, onBack }: { id: number; onBack: () => void }) {
  const { me, adjusters } = useSession();
  const qc = useQueryClient();
  const [tab, setTab] = useState<Tab>('timeline');
  const [stale, setStale] = useState(false);
  const key = ['claim', id];

  const q = useQuery({ queryKey: key, queryFn: () => api.claim(id), refetchInterval: 10_000 });

  /** Every command returns the full fresh claim, so we replace the cache instead of refetching (one round trip). */
  const accept = (c: ClaimDetail) => {
    setStale(false);
    qc.setQueryData(key, c);
    qc.invalidateQueries({ queryKey: ['claims'] });
    qc.invalidateQueries({ queryKey: ['dashboard'] });
  };
  const onError = (e: unknown) => {
    if (e instanceof ApiError && e.isStale) { setStale(true); qc.invalidateQueries({ queryKey: key }); }
  };

  const [transitionTo, setTransitionTo] = useState<ClaimStatus | null>(null);
  const [reason, setReason] = useState('');
  const [settlement, setSettlement] = useState('');
  const [reserve, setReserve] = useState('');
  const [reserveReason, setReserveReason] = useState('');
  const [note, setNote] = useState('');

  const transition = useMutation({
    mutationFn: (to: ClaimStatus) => api.transition(id, {
      to, expectedVersion: q.data!.summary.version, reason: reason || undefined,
      settlementAmount: settlement ? Number(settlement) : undefined,
    }),
    onSuccess: (c) => { accept(c); setTransitionTo(null); setReason(''); setSettlement(''); },
    onError,
  });
  const setReserveM = useMutation({
    mutationFn: () => api.setReserve(id, { amount: Number(reserve), expectedVersion: q.data!.summary.version, reason: reserveReason }),
    onSuccess: (c) => { accept(c); setReserve(''); setReserveReason(''); },
    onError,
  });
  const assign = useMutation({
    mutationFn: (adjusterId: number) => api.assign(id, { adjusterId, expectedVersion: q.data!.summary.version }),
    onSuccess: accept, onError,
  });
  const noteM = useMutation({ mutationFn: () => api.addNote(id, note), onSuccess: (c) => { accept(c); setNote(''); } });

  if (q.isPending) return <Spinner />;
  if (q.isError) return <><button className="link" onClick={onBack}>← Back</button><ErrorBanner error={q.error} onRetry={() => q.refetch()} /></>;
  const c = q.data;
  const s = c.summary;
  const open = c.allowedTransitions.length > 0 && !['SETTLED', 'DENIED', 'CLOSED'].includes(s.status);
  const canReserve = !['SETTLED', 'DENIED', 'CLOSED'].includes(s.status);

  return (
    <section>
      <button className="link" onClick={onBack}>← Back to caseload</button>
      <header className="claim-head">
        <div>
          <h1>{s.claimNumber} <StatusBadge status={s.status} /></h1>
          <p className="muted">{s.type.toLowerCase()} claim · {s.market} · priority {s.priority.toLowerCase()} · v{s.version}</p>
        </div>
        <div className="exposure-box">
          <span className="muted small">Outstanding exposure</span>
          <b>{money(s.outstandingExposure, s.currency)}</b>
          <span className="muted small">Reserve {money(s.reserveAmount, s.currency)} · Paid {money(s.paidAmount, s.currency)}</span>
        </div>
      </header>

      {stale && (
        <div role="alert" className="banner banner-warn">
          Someone else changed this claim. We reloaded the latest version — please review and repeat your action.
          <button className="link" onClick={() => setStale(false)}>Dismiss</button>
        </div>
      )}
      {q.isRefetchError && <div className="banner banner-warn">Showing last known data — can't refresh right now.</div>}
      {s.attention.length > 0 && <div className="banner banner-warn">{s.attention.map((a) => ATTENTION_LABEL[a] ?? a).join(' · ')}</div>}

      <div className="grid-2">
        <div className="card">
          <h3>Claim</h3>
          <dl>
            <dt>Claimant</dt><dd>{c.claimant.fullName}{c.claimant.phone && ` · ${c.claimant.phone}`}{c.claimant.email && ` · ${c.claimant.email}`}</dd>
            <dt>Date of loss</dt><dd>{c.lossDate}{c.lossLocation && ` · ${c.lossLocation}`}</dd>
            <dt>Description</dt><dd>{c.description}</dd>
            <dt>Policy</dt><dd>{c.policy.policyNumber} · sum insured {money(c.policy.sumInsured, c.policy.currency)} · deductible {money(c.policy.deductible, c.policy.currency)} · {c.policy.startDate} → {c.policy.endDate}</dd>
            <dt>Assignee</dt>
            <dd>
              <select aria-label="Reassign" value={s.assignee?.id ?? ''} disabled={!open || assign.isPending}
                      onChange={(e) => e.target.value && assign.mutate(Number(e.target.value))}>
                {!s.assignee && <option value="">Unassigned</option>}
                {adjusters.map((a) => <option key={a.id} value={a.id}>{a.name} ({a.market})</option>)}
              </select>
              {s.assignee?.id !== me.id && open && <button className="link" onClick={() => assign.mutate(me.id)}>Assign to me</button>}
            </dd>
          </dl>
          <ErrorBanner error={assign.error} />
        </div>

        <div className="card">
          <h3>Actions</h3>
          {open ? (
            <div className="btn-row">
              {c.allowedTransitions.map((t) => (
                <button key={t} className={t === 'DENIED' ? 'danger' : 'primary'} onClick={() => { setTransitionTo(t); transition.reset(); }}>
                  → {STATUS_LABEL[t]}
                </button>
              ))}
            </div>
          ) : s.status === 'DENIED' || s.status === 'SETTLED' ? (
            <div className="btn-row">{c.allowedTransitions.map((t) => (
              <button key={t} onClick={() => transition.mutate(t)}>→ {STATUS_LABEL[t]}</button>))}</div>
          ) : <p className="muted">This claim is closed.</p>}

          {transitionTo && (
            <form className="inline-form" onSubmit={(e) => { e.preventDefault(); transition.mutate(transitionTo); }}>
              <b>Move to {STATUS_LABEL[transitionTo]}</b>
              {transitionTo === 'SETTLED' && (
                <Field label={`Settlement amount (${s.currency})`}>
                  <input required type="number" min="0.01" step="0.01" value={settlement} onChange={(e) => setSettlement(e.target.value)} />
                </Field>
              )}
              <Field label={transitionTo === 'DENIED' ? 'Reason (required)' : 'Comment (optional)'}>
                <input required={transitionTo === 'DENIED'} value={reason} onChange={(e) => setReason(e.target.value)} />
              </Field>
              <ErrorBanner error={transition.error} />
              <div className="btn-row">
                <button type="button" onClick={() => setTransitionTo(null)}>Cancel</button>
                <button className="primary" disabled={transition.isPending}>{transition.isPending ? 'Saving…' : 'Confirm'}</button>
              </div>
            </form>
          )}

          {canReserve && (
            <form className="inline-form" onSubmit={(e) => { e.preventDefault(); setReserveM.mutate(); }}>
              <b>Set reserve</b>
              <small className="muted">Your authority: {money(me.authorityLimit, s.currency)}</small>
              <Field label={`New reserve (${s.currency})`}>
                <input required type="number" min="0" step="0.01" value={reserve} onChange={(e) => setReserve(e.target.value)} />
              </Field>
              <Field label="Reason"><input required minLength={3} value={reserveReason} onChange={(e) => setReserveReason(e.target.value)} /></Field>
              <ErrorBanner error={setReserveM.error} />
              <button disabled={setReserveM.isPending}>{setReserveM.isPending ? 'Saving…' : 'Update reserve'}</button>
            </form>
          )}
        </div>
      </div>

      <div className="tabs" role="tablist">
        {(['timeline', 'documents', 'messages'] as Tab[]).map((t) => (
          <button key={t} role="tab" aria-selected={tab === t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>
            {t}{t === 'documents' ? ` (${c.documents.length})` : t === 'messages' ? ` (${c.messages.length})` : ''}
          </button>
        ))}
      </div>

      {tab === 'timeline' && (
        <div>
          <form className="note-form" onSubmit={(e) => { e.preventDefault(); noteM.mutate(); }}>
            <input aria-label="Add a note" placeholder="Add a note…" value={note} onChange={(e) => setNote(e.target.value)} required />
            <button disabled={noteM.isPending}>Add note</button>
          </form>
          <ErrorBanner error={noteM.error} />
          <ul className="timeline">
            {c.events.map((e) => (
              <li key={e.id}>
                <span className="muted small">{dateTime(e.createdAt)} · {e.actor}</span>
                <div><b>{e.type.replace(/_/g, ' ').toLowerCase()}</b>
                  {e.fromStatus && e.toStatus && <> {STATUS_LABEL[e.fromStatus]} → {STATUS_LABEL[e.toStatus]}</>}
                  {e.detail && <> — {e.detail}</>}</div>
              </li>
            ))}
          </ul>
        </div>
      )}
      {tab === 'documents' && <DocumentsTab claimId={id} docs={c.documents} onUploaded={() => qc.invalidateQueries({ queryKey: key })} />}
      {tab === 'messages' && <MessagesTab claim={c} onChanged={() => qc.invalidateQueries({ queryKey: key })} />}
    </section>
  );
}

function DocumentsTab({ claimId, docs, onUploaded }: { claimId: number; docs: ClaimDetail['documents']; onUploaded: () => void }) {
  const [category, setCategory] = useState<DocumentCategory>('PHOTO');
  const upload = useMutation({
    mutationFn: (f: File) => api.uploadDocument(claimId, f, category), onSuccess: onUploaded,
  });
  return (
    <div>
      <div className="note-form">
        <select aria-label="Document category" value={category} onChange={(e) => setCategory(e.target.value as DocumentCategory)}>
          {['PHOTO', 'POLICE_REPORT', 'ESTIMATE', 'INVOICE', 'CORRESPONDENCE', 'OTHER'].map((c) => <option key={c}>{c}</option>)}
        </select>
        <input type="file" aria-label="Choose file" accept="application/pdf,image/jpeg,image/png,text/plain"
               onChange={(e) => { const f = e.target.files?.[0]; if (f) upload.mutate(f); e.target.value = ''; }} />
        {upload.isPending && <span className="muted">Uploading…</span>}
      </div>
      <p className="muted small">PDF, JPEG, PNG or text · max 10 MB</p>
      <ErrorBanner error={upload.error} />
      <table className="table">
        <thead><tr><th>File</th><th>Category</th><th>Size</th><th>Uploaded</th></tr></thead>
        <tbody>
          {docs.map((d) => (
            <tr key={d.id}>
              <td><a href={api.documentUrl(claimId, d.id)}>{d.fileName}</a></td><td>{d.category}</td>
              <td>{bytes(d.sizeBytes)}</td><td>{dateTime(d.uploadedAt)} · {d.uploadedBy}</td>
            </tr>
          ))}
          {docs.length === 0 && <tr><td colSpan={4} className="muted center">No documents yet.</td></tr>}
        </tbody>
      </table>
    </div>
  );
}

function MessagesTab({ claim, onChanged }: { claim: ClaimDetail; onChanged: () => void }) {
  const s = claim.summary;
  const repairers = useQuery({ queryKey: ['repairers', s.market], queryFn: () => api.repairers(s.market) });
  const eligible = (repairers.data ?? []).filter((r) => r.kind === s.type);
  const [repairerId, setRepairerId] = useState<number | ''>('');
  const [body, setBody] = useState('');
  // One idempotency key per *attempt to send this draft*: retrying after a timeout cannot create a duplicate.
  const [draftKey, setDraftKey] = useState(() => crypto.randomUUID());
  const send = useMutation({
    mutationFn: () => api.sendMessage(s.id, { repairerId: Number(repairerId), body }, draftKey),
    onSuccess: () => { setBody(''); setDraftKey(crypto.randomUUID()); onChanged(); },
  });
  const retry = useMutation({ mutationFn: (mid: number) => api.retryMessage(s.id, mid), onSuccess: onChanged });
  const isOpen = !['SETTLED', 'DENIED', 'CLOSED'].includes(s.status);
  return (
    <div>
      {isOpen && (
        <form className="inline-form" onSubmit={(e) => { e.preventDefault(); send.mutate(); }}>
          <Field label="Partner repairer">
            <select required value={repairerId} onChange={(e) => setRepairerId(e.target.value ? Number(e.target.value) : '')}>
              <option value="">Select…</option>
              {eligible.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
            </select>
          </Field>
          <Field label="Message"><textarea required rows={3} value={body} onChange={(e) => setBody(e.target.value)} /></Field>
          <ErrorBanner error={send.error} />
          <button className="primary" disabled={send.isPending}>{send.isPending ? 'Queuing…' : 'Send'}</button>
          <small className="muted">Messages are queued and delivered in the background; failures retry automatically.</small>
        </form>
      )}
      <ul className="timeline">
        {claim.messages.map((m) => (
          <li key={m.id}>
            <span className="muted small">{dateTime(m.createdAt)} · {m.createdBy} → {m.repairerName}</span>
            <div>{m.body}</div>
            <div>
              <span className={`badge msg-${m.status.toLowerCase()}`}>{m.status.toLowerCase()}</span>
              {m.status === 'QUEUED' && m.attempts > 0 && <span className="muted small"> retrying (attempt {m.attempts}) — {m.lastError}</span>}
              {m.status === 'FAILED' && (
                <>
                  <span className="muted small"> {m.lastError}</span>{' '}
                  <button className="link" disabled={retry.isPending} onClick={() => retry.mutate(m.id)}>Retry</button>
                </>
              )}
            </div>
          </li>
        ))}
        {claim.messages.length === 0 && <li className="muted">No messages yet.</li>}
      </ul>
    </div>
  );
}
