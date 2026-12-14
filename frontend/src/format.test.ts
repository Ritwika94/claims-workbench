import { ago, bytes, money } from './format';

describe('format', () => {
  it('formats money per currency without decimals', () => {
    expect(money(12500, 'SGD')).toContain('12,500');
    expect(money(5, 'XXX-bad')).toContain('5');   // falls back instead of throwing
  });
  it('formats relative time', () => {
    const now = Date.parse('2026-12-14T12:00:00Z');
    expect(ago('2026-12-14T11:30:00Z', now)).toBe('30m ago');
    expect(ago('2026-12-14T06:00:00Z', now)).toBe('6h ago');
    expect(ago('2026-12-10T12:00:00Z', now)).toBe('4d ago');
  });
  it('formats bytes', () => { expect(bytes(2048)).toBe('2 KB'); });
});
