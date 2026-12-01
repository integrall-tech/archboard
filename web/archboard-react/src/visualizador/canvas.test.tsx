import { describe, expect, it } from 'vitest';
import { render } from '@testing-library/react';
import { canvasItemStyle, CanvasInterno, escala, fundoCss } from './canvas';
import type { DashboardWidget } from '../modelo';

describe('canvas livre no visualizador', () => {
  // Cenário: Exibição em tela diferente — 1920x1080 numa tela 3840x2160 com contain fica inteiro, ampliado 2x.
  it('contain amplia sem distorcer; cover cobre; stretch estica', () => {
    const tela = { width: 1920, height: 1080 };
    expect(escala('contain', tela, { width: 3840, height: 2160 })).toEqual({ sx: 2, sy: 2 });
    expect(escala('contain', tela, { width: 1920, height: 540 })).toEqual({ sx: 0.5, sy: 0.5 });
    expect(escala('cover', tela, { width: 1920, height: 540 })).toEqual({ sx: 1, sy: 1 });
    expect(escala('stretch', tela, { width: 960, height: 1080 })).toEqual({ sx: 0.5, sy: 1 });
    // Sem altura conhecida, vale a largura.
    expect(escala('contain', tela, { width: 960, height: 0 })).toEqual({ sx: 0.5, sy: 0.5 });
  });

  it('posição em pixels, rotação e camada', () => {
    const w = { id: 'a', type: 't', typeVersion: 1, placement: { x: 10, y: 20, w: 300, h: 200, rotation: 15, z: 4 } } as DashboardWidget;
    expect(canvasItemStyle(w)).toMatchObject({ position: 'absolute', left: 10, top: 20, width: 300, height: 200, zIndex: 4, transform: 'rotate(15deg)' });
    expect(canvasItemStyle({ ...w, placement: { x: 0, y: 0, w: 1, h: 1 } } as DashboardWidget).transform).toBeUndefined();
  });

  it('fundo em cor ou gradiente linear', () => {
    expect(fundoCss('#081318')).toBe('#081318');
    expect(fundoCss({ type: 'linear', angle: 135, stops: ['#0b1d2a', '#081318'] })).toBe('linear-gradient(135deg, #0b1d2a, #081318)');
    expect(fundoCss({ type: 'linear', stops: ['#fff'] })).toBe('#fff');
    expect(fundoCss(null)).toBeUndefined();
    expect(fundoCss({ type: 'radial', stops: [] })).toBeUndefined();
  });

  // ADR-022, item 7: filhos de estrutura em pixels relativos ao canto do pai.
  it('filhos de estrutura ficam relativos ao pai', () => {
    const filhos = [
      { id: 'k1', type: 'kpi-card', typeVersion: 1, parent: { id: 'g' }, placement: { x: 0, y: 0, w: 440, h: 220 } },
      { id: 'k2', type: 'kpi-card', typeVersion: 1, parent: { id: 'g' }, placement: { x: 464, y: 0, w: 440, h: 220 } },
    ] as DashboardWidget[];
    const { container } = render(<CanvasInterno items={filhos} renderItem={(w) => <span>{w.id}</span>} testId="children-g" />);
    const k2 = container.querySelector('[data-canvas-item="k2"]') as HTMLElement;
    expect([k2.style.position, k2.style.left, k2.style.top]).toEqual(['absolute', '464px', '0px']);
  });
});
