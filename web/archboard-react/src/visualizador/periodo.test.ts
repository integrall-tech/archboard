import { describe, expect, it } from 'vitest';
import { presetRange, toDate, toDateRange } from './periodo';

const hoje = new Date(2026, 10, 29, 15, 30); // 29/11/2026, horário local

describe('valores de período (tarefa 3.6)', () => {
  // Cenário: Preset do mês.
  it('thisMonth cobre o mês inteiro', () => {
    expect(toDateRange('thisMonth', hoje)).toEqual({ inicio: '2026-11-01', fim: '2026-11-30' });
  });

  // Cenário: Mês informado pelo hospedeiro.
  it('mês AAAA-MM cobre o mês inteiro, inclusive fevereiro de ano bissexto', () => {
    expect(toDateRange('2026-10', hoje)).toEqual({ inicio: '2026-10-01', fim: '2026-10-31' });
    expect(toDateRange('2028-02', hoje)).toEqual({ inicio: '2028-02-01', fim: '2028-02-29' });
  });

  it('presets relativos a hoje', () => {
    expect(presetRange('today', hoje)).toEqual({ inicio: '2026-11-29', fim: '2026-11-29' });
    expect(presetRange('yesterday', hoje)).toEqual({ inicio: '2026-11-28', fim: '2026-11-28' });
    expect(presetRange('last7Days', hoje)).toEqual({ inicio: '2026-11-23', fim: '2026-11-29' });
    expect(presetRange('last30Days', hoje)).toEqual({ inicio: '2026-10-31', fim: '2026-11-29' });
    expect(presetRange('lastMonth', hoje)).toEqual({ inicio: '2026-10-01', fim: '2026-10-31' });
    expect(presetRange('lastMonth', new Date(2027, 0, 10))).toEqual({ inicio: '2026-12-01', fim: '2026-12-31' });
    expect(presetRange('thisYear', hoje)).toEqual({ inicio: '2026-01-01', fim: '2026-12-31' });
  });

  it('objeto válido passa; o resto é ausente', () => {
    expect(toDateRange({ inicio: '2026-11-01', fim: '2026-11-15' }, hoje)).toEqual({ inicio: '2026-11-01', fim: '2026-11-15' });
    for (const ruim of [{ inicio: '2026-11-15', fim: '2026-11-01' }, { inicio: '2026-02-30', fim: '2026-03-01' }, '2026-13', 'mesQueVem', 42, null]) {
      expect(toDateRange(ruim, hoje)).toBeUndefined();
    }
  });

  it('data: AAAA-MM-DD, today e yesterday', () => {
    expect(toDate('today', hoje)).toBe('2026-11-29');
    expect(toDate('yesterday', hoje)).toBe('2026-11-28');
    expect(toDate('2026-02-28', hoje)).toBe('2026-02-28');
    expect(toDate('2026-02-30', hoje)).toBeUndefined();
  });
});
