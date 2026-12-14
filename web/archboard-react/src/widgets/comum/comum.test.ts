import { describe, expect, it } from 'vitest';
import { resolveRoles } from './papeis';
import { formatDate, formatNumber } from './formato';
import { aggregate } from './agregar';
import type { DataContract, WidgetData } from '../../contrato/widget';

const contrato: DataContract = { roles: [
  { key: 'value', label: 'v', type: 'measure', required: true },
  { key: 'compare', label: 'c', type: 'measure', required: false },
  { key: 'series', label: 's', type: 'measure', required: false, multiple: true },
] };
const dados = (rows: Record<string, unknown>[]): WidgetData => ({ status: 'ready', fields: [], rows, updatedAt: 'x' });
// Intl usa espaço não separável entre o símbolo e o número.
const norm = (s: string) => s.replace(/[  ]/g, ' ');

describe('resolveRoles', () => {
  // Cenário: Campo ligado.
  it('usa o campo da ligação', () => {
    expect(resolveRoles(contrato, { value: 'total' }, dados([{ total: 1 }])).mapping.value).toEqual(['total']);
  });
  it('sem ligação, usa o campo de mesmo nome do papel', () => {
    expect(resolveRoles(contrato, undefined, dados([{ value: 1, compare: 2 }])).mapping).toMatchObject({ value: ['value'], compare: ['compare'] });
  });
  it('papel múltiplo aceita vários campos separados por vírgula e descarta os ausentes', () => {
    expect(resolveRoles(contrato, { value: 'a', series: 'a, b, zz' }, dados([{ a: 1, b: 2 }])).mapping.series).toEqual(['a', 'b']);
  });
  // Cenário: Campo ausente.
  it('papel obrigatório sem campo nos dados fica em missing; opcional não', () => {
    const r = resolveRoles(contrato, { value: 'total' }, dados([{ outro: 1 }]));
    expect(r.missing).toEqual(['value']);
    expect(r.mapping.compare).toEqual([]);
  });
  it('os campos declarados na resposta contam mesmo sem linhas', () => {
    const r = resolveRoles(contrato, undefined, { status: 'empty', fields: [{ field: 'value' }], rows: [], updatedAt: 'x' });
    expect(r.missing).toEqual([]);
  });
});

describe('formatNumber', () => {
  // Cenário: Moeda em português.
  it('moeda do unit do campo, no idioma do provider', () => {
    expect(norm(formatNumber(1284300, { format: 'currency', decimals: 0, unit: 'BRL' }, 'pt-BR'))).toBe('R$ 1.284.300');
    expect(norm(formatNumber(376.41, { format: 'currency', unit: 'BRL' }, 'pt-BR'))).toBe('R$ 376,41');
    expect(formatNumber(1284300, { format: 'currency', decimals: 0, unit: 'BRL' }, 'en-US')).toBe('R$1,284,300');
  });
  // Cenário: Percentual.
  it('percent recebe pontos percentuais', () => {
    expect(formatNumber(71, { format: 'percent' }, 'pt-BR')).toBe('71%');
    expect(formatNumber(86.777, { format: 'percent' }, 'pt-BR')).toBe('86,8%');
  });
  it('inteiro, compacto e valor ausente', () => {
    expect(formatNumber(3412, { format: 'integer' }, 'pt-BR')).toBe('3.412');
    expect(norm(formatNumber(184320, { format: 'compact', currency: 'BRL', decimals: 0 }, 'pt-BR'))).toBe('R$ 184 mil');
    expect(formatNumber(null, {}, 'pt-BR')).toBe('—');
    expect(formatNumber('12.5', {}, 'en-US')).toBe('12.5');
  });
  it('moeda sem código conhecido cai para número', () => {
    expect(formatNumber(10.5, { format: 'currency', unit: '%' }, 'pt-BR')).toBe('10,5');
  });
});

describe('aggregate', () => {
  const rows = [{ v: 1 }, { v: '2' }, { v: null }];
  it('soma as linhas ou usa a primeira', () => {
    expect(aggregate(rows, 'v')).toBe(3);
    expect(aggregate(rows, 'v', 'first')).toBe(1);
    expect(aggregate(rows, 'x')).toBeNull();
    expect(aggregate([], 'v')).toBeNull();
  });
});

describe('formatDate', () => {
  it('datetime como data e hora com minutos, no fuso de quem vê', () => {
    const local = new Date(2026, 11, 13, 16, 17, 47);
    expect(formatDate(local.toISOString(), 'datetime', 'pt-BR')).toBe('13/12/2026, 16:17');
    expect(norm(formatDate(local.toISOString(), 'datetime', 'en-US')!)).toBe('12/13/26, 4:17 PM');
    // Frações de segundo do Java (microssegundos) e hora local sem fuso.
    expect(formatDate('2026-12-13T06:00:00.064834', 'datetime', 'pt-BR')).toBe('13/12/2026, 06:00');
  });
  it('date não muda de dia com o fuso', () => {
    expect(formatDate('2026-12-13', 'date', 'pt-BR')).toBe('13/12/2026');
  });
  it('outro tipo ou valor que não é data: null', () => {
    expect(formatDate('2026-12-13', 'string', 'pt-BR')).toBeNull();
    expect(formatDate('2026-12-13', undefined, 'pt-BR')).toBeNull();
    expect(formatDate('ontem', 'date', 'pt-BR')).toBeNull();
    expect(formatDate('2026-02-31', 'date', 'pt-BR')).toBeNull();
    expect(formatDate('2026-13-45T99:99:00Z', 'datetime', 'pt-BR')).toBeNull();
    expect(formatDate(null, 'date', 'pt-BR')).toBeNull();
  });
});
