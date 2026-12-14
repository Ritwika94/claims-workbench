import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api, setActor } from './api/client';
import type { ClaimFilters } from './api/types';
import { SessionContext } from './context';
import { ErrorBanner, Spinner } from './components/ui';
import { CaseloadPage, defaultFilters } from './pages/Caseload';
import { DashboardPage } from './pages/Dashboard';
import { ClaimDetailPage } from './pages/ClaimDetailPage';

type View = { name: 'dashboard' } | { name: 'caseload' } | { name: 'claim'; id: number };

function parseHash(): View {
  const h = window.location.hash.replace('#', '');
  const m = h.match(/^\/claims\/(\d+)$/);
  if (m) return { name: 'claim', id: Number(m[1]) };
  return h === '/caseload' ? { name: 'caseload' } : { name: 'dashboard' };
}

const STORAGE_KEY = 'claims.actor';
function savedActor(): number | null {
  try { const v = localStorage.getItem(STORAGE_KEY); return v ? Number(v) : null; } catch { return null; }
}

export default function App() {
  const adjusters = useQuery({ queryKey: ['adjusters'], queryFn: api.adjusters, staleTime: Infinity });
  const [actorId, setActorId] = useState<number | null>(savedActor);
  const [view, setView] = useState<View>(parseHash);
  const [filters, setFilters] = useState<ClaimFilters>(defaultFilters);
  const [scope, setScope] = useState<'mine' | 'all'>('mine');

  useEffect(() => {
    const on = () => setView(parseHash());
    window.addEventListener('hashchange', on);
    return () => window.removeEventListener('hashchange', on);
  }, []);

  const list = adjusters.data;
  const me = list?.find((a) => a.id === actorId) ?? list?.[0];
  useEffect(() => { setActor(me?.id ?? null); }, [me?.id]);

  const go = (path: string) => { window.location.hash = path; };

  if (adjusters.isPending) return <main className="page"><Spinner label="Starting workbench…" /></main>;
  if (adjusters.isError || !list || !me) {
    return <main className="page"><ErrorBanner error={adjusters.error ?? new Error('No adjusters configured')} onRetry={() => adjusters.refetch()} /></main>;
  }

  return (
    <SessionContext.Provider value={{ me, adjusters: list }}>
      <header className="topbar">
        <b className="brand">ProtectYou · Claims Workbench</b>
        <nav>
          <a href="#/" className={view.name === 'dashboard' ? 'on' : ''}>Overview</a>
          <a href="#/caseload" className={view.name !== 'dashboard' ? 'on' : ''}>Caseload</a>
        </nav>
        <label className="who">Acting as&nbsp;
          <select value={me.id} onChange={(e) => {
            const id = Number(e.target.value);
            setActorId(id); try { localStorage.setItem(STORAGE_KEY, String(id)); } catch { /* ignore */ }
          }}>
            {list.map((a) => <option key={a.id} value={a.id}>{a.name} ({a.market})</option>)}
          </select>
        </label>
      </header>
      <main className="page">
        {view.name === 'dashboard' && (
          <>
            <div className="scope">
              <button className={scope === 'mine' ? 'on' : ''} onClick={() => setScope('mine')}>My caseload</button>
              <button className={scope === 'all' ? 'on' : ''} onClick={() => setScope('all')}>Whole portfolio</button>
            </div>
            <DashboardPage scope={scope} onOpenAttention={() => {
              setFilters({ ...defaultFilters, attention: true, assignee: scope === 'mine' ? 'me' : 'all' });
              go('/caseload');
            }} />
          </>
        )}
        {view.name === 'caseload' && <CaseloadPage filters={filters} setFilters={setFilters} onOpen={(id) => go(`/claims/${id}`)} />}
        {view.name === 'claim' && <ClaimDetailPage key={view.id} id={view.id} onBack={() => go('/caseload')} />}
      </main>
    </SessionContext.Provider>
  );
}
