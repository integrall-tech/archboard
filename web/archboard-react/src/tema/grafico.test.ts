// O tema é conferido no próprio ECharts, pelo renderizador SVG sem DOM (ADR-020).
import { describe, expect, it } from 'vitest';
import * as echarts from 'echarts/core';
import { BarChart } from 'echarts/charts';
import { GridComponent, LegendComponent } from 'echarts/components';
import { SVGRenderer } from 'echarts/renderers';
import { DEFAULT_THEME } from '@mantine/core';
import { resolveTheme } from './resolver';

echarts.use([BarChart, GridComponent, LegendComponent, SVGRenderer]);

function desenhar(scheme: 'light' | 'dark', palette?: string) {
  const tema = resolveTheme({ scheme, palette }, 'light', DEFAULT_THEME);
  const chart = echarts.init(null, tema.chart as object, { renderer: 'svg', ssr: true, width: 400, height: 300 });
  chart.setOption({
    animation: false,
    legend: {},
    xAxis: { type: 'category', data: ['Norte', 'Sul'] },
    yAxis: { type: 'value' },
    series: [{ name: 'Meta', type: 'bar', data: [3, 5] }, { name: 'Real', type: 'bar', data: [4, 2] }],
  });
  const svg = chart.renderToSVGString();
  chart.dispose();
  return { svg: svg.toLowerCase(), tema };
}

describe('tema do ECharts', () => {
  it.each(['light', 'dark'] as const)('séries com a paleta, eixos e textos com os tokens (%s)', (scheme) => {
    const { svg, tema } = desenhar(scheme);
    expect(svg).toContain(`fill="${tema.palette[0]}"`);
    expect(svg).toContain(`fill="${tema.palette[1]}"`);
    expect(svg).toContain(tema.tokens.dimmed.toLowerCase());
    expect(svg).toContain(tema.tokens.text.toLowerCase());
    expect(svg).toContain(tema.tokens.grid.toLowerCase());
  });

  it('a paleta do painel muda as cores das séries', () => {
    const { svg, tema } = desenhar('light', 'warm');
    expect(tema.palette[0]).toBe('#c2410c');
    expect(svg).toContain('fill="#c2410c"');
  });

  it('o fundo é transparente, para herdar o do cartão', () => {
    const { tema } = desenhar('dark');
    expect(tema.chart.backgroundColor).toBe('transparent');
  });
});
