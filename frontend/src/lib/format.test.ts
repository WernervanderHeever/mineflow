import { date, humanise, lineAmounts, money } from './format';

describe('format', () => {
  it('formats rand amounts', () => {
    expect(money(28750, 'ZAR')).toMatch(/R\s?28[\s ,]750[.,]00/);
  });

  it('matches backend line arithmetic for the specification example', () => {
    expect(lineAmounts(20, 1250, 15)).toEqual({ net: 25000, tax: 3750, gross: 28750 });
    expect(lineAmounts(3, 0.1, 15)).toEqual({ net: 0.3, tax: 0.045, gross: 0.345 });
  });

  it('formats calendar dates without shifting the day', () => {
    expect(date('2026-12-08')).toContain('8');
    expect(date('2026-12-08')).toContain('2026');
  });

  it('humanises enum values', () => {
    expect(humanise('PARTIALLY_RECEIVED')).toBe('Partially received');
  });
});
