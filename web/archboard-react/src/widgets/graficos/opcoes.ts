// Opções do ECharts para cada tipo de gráfico da v1 (RFC-003, seção 4.1). Funções puras: dados e
// props entram, opção sai; o tema (cores, fontes) vem do objeto de tema do painel (ADR-020).
import type { WidgetData } from '../../contrato/widget';
import { formatNumber, toNumber, type FormatOptions, type NumberFormat } from '../comum/formato';
import { fieldOf, fieldsOf, unitOf } from '../comum/papeis';

export type ChartType = 'line' | 'area' | 'column' | 'bar' | 'stacked' | 'grouped' | 'pie' | 'donut' | 'radar' | 'scatter' | 'funnel' | 'combo';

export interface ChartProps {
  title?: unknown;
  format?: NumberFormat;
  decimals?: number;
  legend?: boolean | 'auto' | 'true' | 'false';
  labels?: boolean;
  smooth?: boolean;
  percent?: boolean;
  secondaryAxis?: boolean;
}

export interface ChartContext {
  locale: string;
  /** Rótulo da série de meta (`bar` com `target`). */
  targetLabel: string;
  /** Cor de texto sobre a barra (contraste com a primeira cor da paleta). */
  onBar?: string;
  /** Largura do gráfico em pixels; abaixo de 420, rótulos e raios se ajustam. */
  width?: number;
}

export interface Built {
  option: Record<string, unknown>;
  /** Campo da dimensão clicável, para o evento `select`. */
  selectField?: string;
  /** Valores exibidos, para o resumo acessível. */
  count: number;
  values: number[];
  /** Formato dos valores do resumo. */
  format: FormatOptions;
}

interface Serie { name: string; values: (number | null)[] }
interface Tabela { categories: string[]; series: Serie[] }

const rows = (d: WidgetData) => d.rows ?? [];
const label = (v: unknown) => (v === null || v === undefined ? '' : String(v));

/** Categorias na ordem das linhas; uma série por campo de valor ou, com `series`, por valor da dimensão. */
export function tabular(data: WidgetData, cat: string | undefined, values: readonly string[], seriesField?: string): Tabela {
  const categories: string[] = [];
  const index = new Map<string, number>();
  for (const r of rows(data)) {
    const c = label(cat ? r[cat] : '');
    if (!index.has(c)) { index.set(c, categories.length); categories.push(c); }
  }
  if (seriesField && values[0]) {
    const byName = new Map<string, (number | null)[]>();
    for (const r of rows(data)) {
      const name = label(r[seriesField]);
      if (!byName.has(name)) byName.set(name, categories.map(() => null));
      const arr = byName.get(name)!;
      const i = index.get(label(cat ? r[cat] : ''))!;
      const n = toNumber(r[values[0]]);
      if (n !== null) arr[i] = (arr[i] ?? 0) + n;
    }
    return { categories, series: [...byName].map(([name, v]) => ({ name, values: v })) };
  }
  return {
    categories,
    series: values.map((f) => {
      const arr: (number | null)[] = categories.map(() => null);
      for (const r of rows(data)) {
        const i = index.get(label(cat ? r[cat] : ''))!;
        const n = toNumber(r[f]);
        if (n !== null) arr[i] = (arr[i] ?? 0) + n;
      }
      return { name: f, values: arr };
    }),
  };
}

export function showLegend(legend: ChartProps['legend'], items: number): boolean {
  if (legend === true || legend === 'true') return true;
  if (legend === false || legend === 'false') return false;
  return items > 1;
}

const nums = (series: Serie[]) => series.flatMap((s) => s.values.filter((v): v is number => v !== null));

function formatters(props: ChartProps, unit: string | undefined, locale: string) {
  const fmt: FormatOptions = { format: props.format, decimals: props.decimals, unit };
  const value = (v: unknown) => formatNumber(v, fmt, locale);
  // Eixo: compacto, salvo percentual.
  const axisFmt: FormatOptions = props.format === 'percent' ? { format: 'percent', decimals: 0 } : { format: 'compact', unit: props.format === 'currency' ? unit : undefined };
  const axis = (v: unknown) => formatNumber(v, axisFmt, locale);
  return { fmt, value, axis };
}

const legendOf = (show: boolean) => ({ show, type: 'scroll', bottom: 0 });
// containLabel reserva o espaço dos rótulos dos eixos acima da legenda (ECharts 6: LegacyGridContainLabel, em EChart.tsx).
const gridOf = (legend: boolean) => ({ left: 8, right: 16, top: 16, bottom: legend ? 32 : 8, containLabel: true });

function cartesian(type: ChartType, props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  const cat = fieldOf(data, 'category');
  const values = fieldsOf(data, 'value');
  const t = tabular(data, cat, values, fieldOf(data, 'series'));
  const unit = unitOf(data, values[0]);
  const f = formatters(props, unit, ctx.locale);
  const horizontal = type === 'bar';
  const stacked = type === 'stacked';
  const percent = stacked && props.percent === true;

  let series = t.series;
  if (percent) {
    const totals = t.categories.map((_, i) => series.reduce((s, x) => s + (x.values[i] ?? 0), 0));
    series = series.map((s) => ({ ...s, values: s.values.map((v, i) => (v === null || totals[i] === 0 ? null : (v / totals[i]!) * 100)) }));
  }
  const valueFmt = percent ? (v: unknown) => formatNumber(v, { format: 'percent', decimals: 1 }, ctx.locale) : f.value;
  const axisFmt = percent ? (v: unknown) => formatNumber(v, { format: 'percent', decimals: 0 }, ctx.locale) : f.axis;

  // Meta (só em `bar`): marca fina sobre cada barra; o rótulo da barra vira o percentual da meta.
  const targetField = type === 'bar' ? fieldOf(data, 'target') : undefined;
  const target = targetField ? tabular(data, cat, [targetField]).series[0]!.values : null;

  const kind = type === 'line' || type === 'area' ? 'line' : 'bar';
  const legend = showLegend(props.legend, series.length + (target ? 1 : 0));
  const out: Record<string, unknown>[] = series.map((s) => ({
    name: s.name,
    type: kind,
    data: s.values,
    ...(stacked ? { stack: 'total' } : {}),
    ...(kind === 'line' ? { smooth: props.smooth === true, showSymbol: t.categories.length <= 31 } : {}),
    ...(type === 'area' ? { areaStyle: { opacity: 0.15 } } : {}),
    ...(kind === 'bar' ? { barMaxWidth: 48 } : {}),
    // Com meta, o percentual fica dentro da barra, para não cruzar a marca da meta.
    label: target
      ? { show: props.labels !== false, position: horizontal ? 'insideRight' : 'insideTop', color: ctx.onBar, textBorderWidth: 0,
          formatter: (p: { dataIndex: number; value: number }) => {
            const g = target[p.dataIndex];
            return g ? formatNumber((p.value / g) * 100, { format: 'percent', decimals: 0 }, ctx.locale) : '';
          } }
      : { show: props.labels === true, position: kind === 'bar' ? (horizontal ? 'right' : 'top') : 'top', formatter: (p: { value: number }) => valueFmt(p.value) },
    emphasis: { focus: 'series' },
  }));
  if (target) {
    out.push({
      name: ctx.targetLabel, type: 'scatter', data: target, symbol: 'rect',
      symbolSize: horizontal ? [3, 20] : [20, 3], z: 5, tooltip: { valueFormatter: f.value },
    });
  }
  const categoryAxis = { type: 'category', data: t.categories, ...(horizontal ? { inverse: true } : {}) };
  const valueAxis = { type: 'value', axisLabel: { formatter: axisFmt, hideOverlap: true }, ...(percent ? { max: 100 } : {}) };
  return {
    option: {
      grid: gridOf(legend),
      legend: legendOf(legend),
      tooltip: { trigger: 'axis', valueFormatter: valueFmt },
      xAxis: horizontal ? valueAxis : categoryAxis,
      yAxis: horizontal ? categoryAxis : valueAxis,
      series: out,
    },
    selectField: cat,
    count: t.categories.length,
    values: nums(t.series),
    format: f.fmt,
  };
}

function pie(type: ChartType, props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  const cat = fieldOf(data, 'category');
  const v = fieldOf(data, 'value');
  const t = tabular(data, cat, v ? [v] : []);
  const values = t.series[0]?.values ?? [];
  const f = formatters(props, unitOf(data, v), ctx.locale);
  const total = values.reduce<number>((s, x) => s + (x ?? 0), 0);
  const pct = (x: number) => formatNumber(total ? (x / total) * 100 : 0, { format: 'percent', decimals: 0 }, ctx.locale);
  // Uma série só: na legenda automática ela não aparece, e os rótulos já nomeiam cada item.
  const legend = showLegend(props.legend, 1);
  const funnel = type === 'funnel';
  // Abaixo de 560 px, rótulos presos à borda: entre 420 e 560 os nomes longos ainda saíam do cartão (telão).
  const narrow = (ctx.width ?? Infinity) < 560;
  const items = t.categories.map((name, i) => ({ name, value: values[i] ?? 0 }));
  return {
    option: {
      legend: legendOf(legend),
      tooltip: { trigger: 'item', valueFormatter: f.value },
      series: [funnel
        // Rótulos à direita do funil: dentro, as faixas estreitas do fim cortariam o texto.
        ? { type: 'funnel', data: [...items].sort((a, b) => b.value - a.value), top: 8, bottom: legend ? 32 : 8, left: '4%', width: '52%', gap: 2,
            label: { show: props.labels !== false, position: 'right', formatter: (p: { name: string; value: number }) => `${p.name}: ${f.value(p.value)}` } }
        : { type: 'pie', data: items, radius: type === 'donut' ? (narrow ? ['32%', '50%'] : ['50%', '75%']) : [0, narrow ? '50%' : '75%'], center: ['50%', legend ? '45%' : '50%'],
            // Em largura pequena, raio menor e rótulos presos à borda do cartão (alignTo 'edge'): o ECharts limita a
            // largura do texto ao espaço até a borda e quebra a linha, e nada sai do cartão.
            label: { show: props.labels !== false, formatter: (p: { name: string; value: number }) => `${p.name} ${pct(p.value)}`,
              ...(narrow ? { alignTo: 'edge', edgeDistance: 6, overflow: 'break', lineHeight: 14 } : {}) },
            ...(narrow ? { labelLine: { length: 6, length2: 0 } } : {}),
            avoidLabelOverlap: true }],
    },
    selectField: cat,
    count: t.categories.length,
    values: values.filter((x): x is number => x !== null),
    format: f.fmt,
  };
}

function radar(props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  const cat = fieldOf(data, 'category');
  const values = fieldsOf(data, 'value');
  const t = tabular(data, cat, values);
  const f = formatters(props, unitOf(data, values[0]), ctx.locale);
  const all = nums(t.series);
  const max = Math.max(1, ...all) * 1.1;
  const legend = showLegend(props.legend, t.series.length);
  return {
    option: {
      legend: legendOf(legend),
      tooltip: { trigger: 'item', valueFormatter: f.value },
      radar: { indicator: t.categories.map((name) => ({ name, max })), radius: '60%', center: ['50%', legend ? '45%' : '50%'] },
      series: [{ type: 'radar', data: t.series.map((s) => ({ name: s.name, value: s.values.map((x) => x ?? 0) })), areaStyle: { opacity: 0.1 } }],
    },
    count: t.categories.length,
    values: all,
    format: f.fmt,
  };
}

function scatter(props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  const x = fieldOf(data, 'x');
  const y = fieldOf(data, 'y');
  const s = fieldOf(data, 'series');
  const groups = new Map<string, [number, number][]>();
  for (const r of rows(data)) {
    const a = toNumber(x ? r[x] : null);
    const b = toNumber(y ? r[y] : null);
    if (a === null || b === null) continue;
    const g = s ? label(r[s]) : (y ?? '');
    if (!groups.has(g)) groups.set(g, []);
    groups.get(g)!.push([a, b]);
  }
  const f = formatters(props, unitOf(data, y), ctx.locale);
  const fx = formatters({}, unitOf(data, x), ctx.locale);
  const legend = showLegend(props.legend, groups.size);
  const points = [...groups.values()].flat();
  return {
    option: {
      grid: gridOf(legend),
      legend: legendOf(legend),
      tooltip: { trigger: 'item', formatter: (p: { seriesName: string; value: [number, number] }) => `${p.seriesName}<br/>${fx.value(p.value[0])} · ${f.value(p.value[1])}` },
      xAxis: { type: 'value', axisLabel: { formatter: fx.axis, hideOverlap: true } },
      yAxis: { type: 'value', axisLabel: { formatter: f.axis } },
      series: [...groups].map(([name, d]) => ({ name, type: 'scatter', data: d, symbolSize: 10 })),
    },
    selectField: s,
    count: points.length,
    values: points.map((p) => p[1]),
    format: f.fmt,
  };
}

function combo(props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  const cat = fieldOf(data, 'category');
  const bars = fieldsOf(data, 'value');
  const lines = fieldsOf(data, 'line');
  const t = tabular(data, cat, [...bars, ...lines]);
  const f = formatters(props, unitOf(data, bars[0] ?? lines[0]), ctx.locale);
  const fl = formatters(props, unitOf(data, lines[0]), ctx.locale);
  const second = props.secondaryAxis === true && lines.length > 0;
  const legend = showLegend(props.legend, t.series.length);
  return {
    option: {
      grid: gridOf(legend),
      legend: legendOf(legend),
      tooltip: { trigger: 'axis', valueFormatter: f.value },
      xAxis: { type: 'category', data: t.categories },
      yAxis: second
        ? [{ type: 'value', axisLabel: { formatter: f.axis } }, { type: 'value', axisLabel: { formatter: fl.axis }, splitLine: { show: false } }]
        : { type: 'value', axisLabel: { formatter: f.axis } },
      series: t.series.map((s, i) => {
        const isLine = i >= bars.length;
        return { name: s.name, type: isLine ? 'line' : 'bar', data: s.values, ...(isLine && second ? { yAxisIndex: 1 } : {}),
          ...(isLine ? { smooth: props.smooth === true } : { barMaxWidth: 48 }), label: { show: props.labels === true, formatter: (p: { value: number }) => f.value(p.value) } };
      }),
    },
    selectField: cat,
    count: t.categories.length,
    values: nums(t.series),
    format: f.fmt,
  };
}

export function buildChart(type: ChartType, props: ChartProps, data: WidgetData, ctx: ChartContext): Built {
  switch (type) {
    case 'pie': case 'donut': case 'funnel': return pie(type, props, data, ctx);
    case 'radar': return radar(props, data, ctx);
    case 'scatter': return scatter(props, data, ctx);
    case 'combo': return combo(props, data, ctx);
    default: return cartesian(type, props, data, ctx);
  }
}
