import { describe, expect, it } from 'vitest';
import { createWidgetRegistry, REGISTRY_ERROR, WidgetRegistryError } from './registro';
import { definicao } from '../../test/apoio';

const codigo = (f: () => unknown) => {
  try { f(); } catch (e) { return (e as WidgetRegistryError).code; }
  return null;
};

describe('registro de widgets (tarefa 2.2)', () => {
  it('acha pelo tipo e lista na ordem de registro', () => {
    const a = definicao('kpi-card', () => null);
    const b = definicao('vendax.rota', () => null);
    const r = createWidgetRegistry([a], [b]);
    expect(r.get('vendax.rota')).toBe(b);
    expect(r.has('kpi-card')).toBe(true);
    expect(r.get('nao-existe')).toBeUndefined();
    expect(r.list().map((d) => d.type)).toEqual(['kpi-card', 'vendax.rota']);
  });

  it('recusa tipo repetido, inclusive um do catálogo', () => {
    expect(codigo(() => createWidgetRegistry([definicao('kpi-card', () => null)], [definicao('kpi-card', () => null)])))
      .toBe(REGISTRY_ERROR.DUPLICATE);
  });

  it('recusa definição inválida', () => {
    expect(codigo(() => createWidgetRegistry([definicao('Kpi Card', () => null)]))).toBe(REGISTRY_ERROR.INVALID);
    expect(codigo(() => createWidgetRegistry([definicao('a', () => null, { typeVersion: 0 })]))).toBe(REGISTRY_ERROR.INVALID);
    expect(codigo(() => createWidgetRegistry([definicao('a', () => null, { platforms: ['flutter'] })]))).toBe(REGISTRY_ERROR.INVALID);
    expect(codigo(() => createWidgetRegistry([{ ...definicao('a', () => null), render: undefined as never }]))).toBe(REGISTRY_ERROR.INVALID);
  });

  it('registros diferentes não se enxergam', () => {
    const r1 = createWidgetRegistry([definicao('so-um', () => null)]);
    const r2 = createWidgetRegistry([]);
    expect(r1.has('so-um')).toBe(true);
    expect(r2.has('so-um')).toBe(false);
  });
});
