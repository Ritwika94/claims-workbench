import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { vi } from 'vitest';
import { ClaimDetailPage } from './ClaimDetailPage';
import { SessionContext } from '../context';
import type { ClaimDetail } from '../api/types';

const me = { id: 1, name: 'Priya Raman', email: 'p@x', market: 'SG', authorityLimit: 100000 };

function claim(version: number, status: ClaimDetail['summary']['status'] = 'NEW', allowed: ClaimDetail['allowedTransitions'] = ['UNDER_REVIEW', 'DENIED']): ClaimDetail {
  return {
    summary: { id: 5, claimNumber: 'CLM-2026-001005', type: 'MOTOR', status, priority: 'HIGH', market: 'SG', currency: 'SGD',
      claimantName: 'Jane Doe', policyNumber: 'POL-SG-1', assignee: { id: 1, name: 'Priya Raman' }, reserveAmount: 0, paidAmount: 0,
      outstandingExposure: 0, reportedAt: '2026-12-10T00:00:00Z', lastActivityAt: '2026-12-10T00:00:00Z', attention: [], version },
    policy: { policyNumber: 'POL-SG-1', holderName: 'Jane Doe', product: 'MOTOR', currency: 'SGD', sumInsured: 80000, deductible: 500, startDate: '2026-01-01', endDate: '2026-12-31' },
    claimant: { fullName: 'Jane Doe' }, lossDate: '2026-12-09', description: 'Rear-ended', allowedTransitions: allowed,
    events: [], documents: [], messages: [],
  };
}

function renderPage() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <SessionContext.Provider value={{ me, adjusters: [me] }}>
        <ClaimDetailPage id={5} onBack={() => {}} />
      </SessionContext.Provider>
    </QueryClientProvider>);
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

afterEach(() => vi.restoreAllMocks());

describe('ClaimDetailPage', () => {
  it('shows only the transitions the backend allows', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(json(claim(1)));
    renderPage();
    expect(await screen.findByRole('button', { name: /Under review/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Denied/ })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Settled/ })).not.toBeInTheDocument();
  });

  it('sends the loaded version and shows a stale-data warning on 409', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/transition')) return json({ code: 'STALE_VERSION', detail: 'changed', currentVersion: 4 }, 409);
      return json(claim(1));
    });
    renderPage();
    await userEvent.click(await screen.findByRole('button', { name: /Under review/ }));
    await userEvent.click(await screen.findByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText(/Someone else changed this claim/)).toBeInTheDocument();
    const call = fetchSpy.mock.calls.find((c) => String(c[0]).endsWith('/transition'))!;
    expect(JSON.parse(String(call[1]!.body))).toMatchObject({ to: 'UNDER_REVIEW', expectedVersion: 1 });
  });

  it('shows a business-rule error from the server without crashing', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) =>
      String(input).endsWith('/transition')
        ? json({ code: 'RESERVE_REQUIRED', detail: 'Set a reserve greater than zero before approving the claim.' }, 422)
        : json(claim(2, 'UNDER_REVIEW', ['APPROVED', 'DENIED'])));
    renderPage();
    await userEvent.click(await screen.findByRole('button', { name: /Approved/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(/Set a reserve/));
  });
});
