import { describe, expect, it } from 'vitest';
import { applyInteraction } from './interacoes';
import { cardStyle, widgetTheme } from './estilo';
import { TEMA } from '../../test/apoio';
import type { DashboardWidget } from '../modelo';

const rosca: DashboardWidget = { id: 'r', type: 'donut', typeVersion: 1, placement: {}, interactions: [{ event: 'select', variable: 'familia' }] };

describe('applyInteraction', () => {
  it('grava o value do evento na variável ligada', () => {
    expect(applyInteraction(rosca, 'select', { field: 'familia', value: 'Bebidas' }, {})).toEqual({ familia: 'Bebidas' });
  });

  it('o mesmo valor de novo limpa a escolha; outro valor troca', () => {
    expect(applyInteraction(rosca, 'select', { value: 'Bebidas' }, { familia: 'Bebidas', filial: 'mga' })).toEqual({ filial: 'mga' });
    expect(applyInteraction(rosca, 'select', { value: 'Frios' }, { familia: 'Bebidas' })).toEqual({ familia: 'Frios' });
  });

  it('evento sem ligação, widget sem interactions ou payload sem value não mudam nada', () => {
    const c = { filial: 'mga' };
    expect(applyInteraction(rosca, 'click', { value: 1 }, c)).toBe(c);
    expect(applyInteraction({ ...rosca, interactions: undefined }, 'select', { value: 1 }, c)).toBe(c);
    expect(applyInteraction(rosca, 'select', 'texto', c)).toBe(c);
    expect(applyInteraction(undefined, 'select', { value: 1 }, c)).toBe(c);
  });
});

describe('estilo por widget', () => {
  // Cenário: Fundo próprio.
  it('cada chave sobrescreve o tema; as ausentes seguem o tema', () => {
    expect(cardStyle(TEMA, { background: '#fff3bf' })).toMatchObject({
      background: '#fff3bf', border: `1px solid ${TEMA.tokens.border}`, borderRadius: 8, color: TEMA.tokens.text,
    });
    expect(cardStyle(TEMA, { borderColor: '#f00', borderWidth: 0, radius: 0, padding: 12, textColor: '#123' })).toMatchObject({
      border: '0px solid #f00', borderRadius: 0, padding: 12, color: '#123',
    });
  });

  it('a cor de texto própria chega aos tokens, ao tema do gráfico e ao das tabelas', () => {
    const t = widgetTheme(TEMA, { textColor: '#123456' });
    expect(t.tokens.text).toBe('#123456');
    expect((t.chart.textStyle as { color: string }).color).toBe('#123456');
    expect(t.table.text).toBe('#123456');
    expect(widgetTheme(TEMA, { background: '#fff' })).toBe(TEMA);
  });
});
