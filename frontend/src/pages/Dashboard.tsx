import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { useSession } from '../context';
import { ErrorBanner, Spinner } from '../components/ui';
import { money, STATUS_LABEL } from '../format';
import type { ClaimStatus } from '../api/types';

export function DashboardPage({ scope, onOpenAttention }: { scope: 'mine' | 'all'; onOpenAttention: () => void }) {
  const { me } = useSession();
  const q = useQuery({
    queryKey: ['dashboard', scope, me.id],
    queryFn: () => api.dashboard(scope === 'mine' ? me.id : undefined),
    refetchInterval: 30_000,
  });
  if (q.isPending) return <Spinner />;
  if (q.isError) return <ErrorBanner error={q.error} onRetry={() => q.refetch()} />;
  const d = q.data;
  return (
    <section>
      <div className="kpis">
        <div className="kpi"><span className="kpi-n">{d.openClaims}</span><span>Open claims</span></div>
        <button className="kpi kpi-warn" onClick={onOpenAttention} aria-label="Show claims needing attention">
          <span className="kpi-n">{d.needsAttention}</span><span>Need attention</span>
        </button>
      </div>

      <h2>Outstanding liability exposure</h2>
      <p className="muted">Reserve minus paid, on open claims. Shown per currency — no FX conversion is applied.</p>
      {d.exposure.length === 0 ? <p>No open exposure.</p> : (
        <table className="table">
          <thead><tr><th>Currency</th><th>Open claims</th><th className="num">Reserved</th><th className="num">Paid</th><th className="num">Outstanding</th></tr></thead>
          <tbody>
            {d.exposure.map((e) => (
              <tr key={e.currency}>
                <td>{e.currency}</td><td>{e.openClaims}</td>
                <td className="num">{money(e.reserved, e.currency)}</td>
                <td className="num">{money(e.paid, e.currency)}</td>
                <td className="num strong">{money(e.outstanding, e.currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <h2>Open claims by status</h2>
      <div className="status-row">
        {Object.entries(d.byStatus).map(([s, n]) => (
          <div key={s} className="status-chip"><b>{n}</b> {STATUS_LABEL[s as ClaimStatus]}</div>
        ))}
      </div>
      <p className="muted small">As of {new Date(d.asOf).toLocaleTimeString()} · refreshes automatically</p>
    </section>
  );
}
