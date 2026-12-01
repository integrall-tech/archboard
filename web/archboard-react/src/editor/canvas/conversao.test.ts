import { describe, expect, it } from 'vitest';
import type { Dashboard } from '../../modelo';
import { createEditorStore } from '../store';
import { canvasParaGrade, converterModo, gradeParaCanvas } from './conversao';

const grade: Dashboard = {
  schemaVersion: 1, name: 'Vendas', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200, md: 996, sm: 768, xs: 480 } },
  widgets: [
    { id: 'k', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, data: { dataset: 'vendas.total' }, props: { title: 'Faturamento' }, style: { radius: 4 } },
    { id: 'l', type: 'line', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 18, h: 12 }, xs: { x: 0, y: 6, w: 24, h: 8 } } },
    { id: 'c', type: 'container', typeVersion: 1, placement: { lg: { x: 0, y: 12, w: 12, h: 10 } } },
    { id: 'f', type: 'kpi-card', typeVersion: 1, parent: { id: 'c' }, placement: { lg: { x: 12, y: 0, w: 12, h: 4 } } },
  ],
} as Dashboard;

describe('conversão entre modos', () => {
  // Cenário: Grade para canvas — pixels equivalentes ao lg, dados e estilo preservados, um passo de desfazer.
  it('grade para canvas 1920x1080 a partir do lg', () => {
    const c = gradeParaCanvas(grade, { width: 1920, height: 1080 });
    expect(c.layout).toEqual({ mode: 'canvas', width: 1920, height: 1080, fit: 'contain' });
    const k = c.widgets.find((w) => w.id === 'k')!;
    // k = 1920/1200 = 1,6: gap 12,8; coluna = (1920 - 12,8*25)/24 = 66,67; linha 25,6.
    expect(k.placement).toEqual({ x: 13, y: 13, w: 464, h: 218, rotation: 0, z: 1 });
    expect([k.data, k.props, k.style]).toEqual([grade.widgets[0]!.data, grade.widgets[0]!.props, grade.widgets[0]!.style]);
    const l = c.widgets.find((w) => w.id === 'l')!.placement as unknown as { x: number; w: number };
    // A linha começa onde o KPI termina, mais um vão.
    expect(l.x).toBe(13 + 464 + 13);
    expect(l.x + l.w).toBeGreaterThanOrEqual(1920 - 14);
    // Filho do contêiner: relativo ao pai, na grade interna sobre a largura dele.
    const f = c.widgets.find((w) => w.id === 'f')!.placement as unknown as { x: number; y: number };
    expect(f.y).toBe(13);
    expect(f.x).toBeGreaterThan(400);
  });

  it('canvas para grade volta ao lg de onde veio', () => {
    const ida = gradeParaCanvas(grade, { width: 1920, height: 1080 });
    const volta = canvasParaGrade(ida);
    expect(volta.layout.mode).toBe('grid');
    expect(volta.widgets.map((w) => [w.id, w.placement.lg])).toEqual([
      ['k', { x: 0, y: 0, w: 6, h: 6 }],
      ['l', { x: 6, y: 0, w: 18, h: 12 }],
      ['c', { x: 0, y: 12, w: 12, h: 10 }],
      ['f', { x: 12, y: 0, w: 12, h: 4 }],
    ]);
  });

  it('a conversão é um único passo de desfazer', () => {
    const store = createEditorStore(grade);
    store.execute(converterModo((d) => gradeParaCanvas(d, { width: 1920, height: 1080 })));
    expect(store.getState().doc.layout.mode).toBe('canvas');
    store.undo();
    expect(store.getState().doc).toEqual(grade);
    expect(store.getState().canUndo).toBe(false);
  });
});
