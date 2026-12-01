import { describe, expect, it } from 'vitest';
import type { Dashboard, DashboardWidget } from '../modelo';
import { cloneForInsert, collect, parseClipboard } from './copia';

const w = (id: string, type: string, y: number, extra: Partial<DashboardWidget> = {}): DashboardWidget =>
  ({ id, type, typeVersion: 1, placement: { lg: { x: 0, y, w: 6, h: 4 } }, ...extra });
const doc: Dashboard = {
  schemaVersion: 1, name: 'x', layout: { mode: 'grid' },
  widgets: [
    w('kpi-card-1', 'kpi-card', 0, { data: { dataset: 'vendas.total' }, style: { background: '#fff' } }),
    w('caixa', 'container', 4),
    w('kpi-card-2', 'kpi-card', 0, { parent: { id: 'caixa' } }),
    w('abas', 'tabs', 12, { props: { tabs: [{ key: 'v' }] } }),
    w('line-1', 'line', 0, { parent: { id: 'abas', slot: 'v' } }),
  ],
};

describe('copiar, colar e duplicar', () => {
  it('a seleção leva os filhos das estruturas, na ordem do documento', () => {
    expect(collect(doc, ['caixa']).map((x) => x.id)).toEqual(['caixa', 'kpi-card-2']);
  });

  it('cópias têm ids novos e o filho aponta para a cópia do pai; a raiz vai para o fim da grade', () => {
    const copias = cloneForInsert(doc, collect(doc, ['caixa']));
    expect(copias.map((x) => x.id)).toEqual(['container-1', 'kpi-card-3']);
    expect(copias[1]!.parent).toEqual({ id: 'container-1' });
    expect(copias[0]!.parent).toBeUndefined();
    expect(copias[0]!.placement.lg).toEqual({ x: 0, y: 16, w: 6, h: 4 });
    // O filho continua na posição dele dentro da cópia do pai.
    expect(copias[1]!.placement.lg).toEqual({ x: 0, y: 0, w: 6, h: 4 });
  });

  it('duplicar um filho mantém o pai e o slot, no fim daquela grade', () => {
    const [c] = cloneForInsert(doc, collect(doc, ['line-1']));
    expect(c!.parent).toEqual({ id: 'abas', slot: 'v' });
    expect(c!.placement.lg!.y).toBe(4);
  });

  it('colar em outro painel sem o pai deixa a cópia na grade do painel; dados e estilo vão junto', () => {
    const outro: Dashboard = { ...doc, widgets: [w('kpi-card-1', 'kpi-card', 0)] };
    const copias = cloneForInsert(outro, [doc.widgets[2]!, doc.widgets[0]!]);
    expect(copias[0]!.parent).toBeUndefined();
    expect(copias[1]).toMatchObject({ id: 'kpi-card-3', data: { dataset: 'vendas.total' }, style: { background: '#fff' } });
  });

  it('área de transferência só aceita o formato do ArchBoard', () => {
    expect(parseClipboard(JSON.stringify({ archboard: 'widgets', widgets: [doc.widgets[0]] }))).toHaveLength(1);
    expect(parseClipboard('texto qualquer')).toBeNull();
    expect(parseClipboard(JSON.stringify({ widgets: [] }))).toBeNull();
  });
});
