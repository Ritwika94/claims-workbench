import { afterEach, vi } from 'vitest';
import { api, ApiError, claimsQuery, setActor } from './client';
import { defaultFilters } from '../pages/Caseload';

afterEach(() => vi.restoreAllMocks());

describe('claimsQuery', () => {
  it('encodes filters, assignee and paging', () => {
    const qs = claimsQuery({ ...defaultFilters, status: ['NEW', 'APPROVED'], q: ' rear ', attention: true }, 7);
    const p = new URLSearchParams(qs);
    expect(p.getAll('status')).toEqual(['NEW', 'APPROVED']);
    expect(p.get('q')).toBe('rear');
    expect(p.get('attention')).toBe('true');
    expect(p.get('assigneeId')).toBe('7');
    expect(p.get('size')).toBe('25');
  });
  it('uses unassigned flag instead of an id', () => {
    const p = new URLSearchParams(claimsQuery({ ...defaultFilters, assignee: 'unassigned' }, 7));
    expect(p.get('unassigned')).toBe('true');
    expect(p.get('assigneeId')).toBeNull();
  });
});

describe('request error handling', () => {
  it('turns a 409 problem+json into a stale ApiError and sends the actor header', async () => {
    setActor(3);
    const spy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(
      JSON.stringify({ code: 'STALE_VERSION', detail: 'changed', currentVersion: 9 }),
      { status: 409, headers: { 'Content-Type': 'application/problem+json' } }));
    const err = await api.transition(1, { to: 'UNDER_REVIEW', expectedVersion: 2 }).catch((e) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect(err.isStale).toBe(true);
    expect(err.currentVersion).toBe(9);
    expect((spy.mock.calls[0][1]!.headers as Headers).get('X-Adjuster-Id')).toBe('3');
  });
  it('maps network failure to a friendly NETWORK error', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('failed'));
    const err = await api.adjusters().catch((e) => e);
    expect(err.code).toBe('NETWORK');
    expect(err.message).toMatch(/Could not reach/);
  });
});
