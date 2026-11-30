// Gráfico ECharts (ADR-020): instância própria do widget, criada e descartada no ciclo de vida dele,
// com renderizador SVG (texto no DOM) e o tema do painel. Trocar o tema recria a instância.
import { useEffect, useRef } from 'react';
import * as echarts from 'echarts/core';
import { BarChart, FunnelChart, LineChart, MapChart, PieChart, RadarChart, ScatterChart } from 'echarts/charts';
import { GridComponent, LegendComponent, RadarComponent, TooltipComponent, VisualMapComponent } from 'echarts/components';
import { SVGRenderer } from 'echarts/renderers';
import { LegacyGridContainLabel } from 'echarts/features';

echarts.use([BarChart, FunnelChart, LineChart, MapChart, PieChart, RadarChart, ScatterChart,
  GridComponent, LegendComponent, RadarComponent, TooltipComponent, VisualMapComponent, SVGRenderer,
  // ECharts 6 trocou containLabel por outerBounds; com ele, os rótulos dos eixos invadem a legenda.
  LegacyGridContainLabel]);

/** Registro de recortes geográficos no ECharts (mapa coroplético, ADR-020 e ADR-021). */
export const registerMap = (name: string, geoJson: object) => echarts.registerMap(name, geoJson as Parameters<typeof echarts.registerMap>[1]);

export interface ChartClick {
  name: string;
  seriesName?: string;
  dataIndex: number;
  seriesType?: string;
}

export interface EChartProps {
  option: Record<string, unknown>;
  theme: Readonly<Record<string, unknown>>;
  width: number;
  height: number;
  onClick?: (p: ChartClick) => void;
}

const reducedMotion = () => typeof window !== 'undefined' && typeof window.matchMedia === 'function'
  && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

export function EChart({ option, theme, width, height, onClick }: EChartProps) {
  const el = useRef<HTMLDivElement>(null);
  const chart = useRef<echarts.ECharts | null>(null);
  const click = useRef(onClick);
  click.current = onClick;
  const optionRef = useRef(option);
  optionRef.current = option;

  useEffect(() => {
    const c = echarts.init(el.current!, theme as object, { renderer: 'svg', width, height });
    c.on('click', (p) => click.current?.({ name: String(p.name ?? ''), seriesName: p.seriesName, dataIndex: p.dataIndex, seriesType: p.seriesType }));
    c.setOption({ animation: !reducedMotion(), ...optionRef.current }, { notMerge: true });
    chart.current = c;
    return () => { c.dispose(); chart.current = null; };
    // A instância é recriada só quando o tema muda; opção e tamanho são atualizados abaixo.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [theme]);

  useEffect(() => { chart.current?.setOption({ animation: !reducedMotion(), ...option }, { notMerge: true }); }, [option]);
  useEffect(() => { chart.current?.resize({ width, height }); }, [width, height]);

  return <div ref={el} aria-hidden style={{ width, height }} />;
}
