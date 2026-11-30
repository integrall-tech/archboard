// choropleth-br (RFC-003, seção 4.1; ADR-021): mapa coroplético do Brasil por UF (recorte embutido) ou
// por município (recorte do provider). Regiões casadas por codarea; crédito "Fonte: IBGE" visível.
import { useMemo } from 'react';
import { Center, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, SELECT_EVENT, catalogWidget, role } from '../comum/definir';
import { formatNumber, toNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo } from '../comum/Titulo';
import { EChart, registerMap, type ChartClick } from '../graficos/EChart';
import { showLegend } from '../graficos/opcoes';
import brUf from './br-uf.json';
import { regionCode, ufName } from './uf';

export interface ChoroplethProps {
  title?: I18nText;
  level?: 'uf' | 'municipio';
  format?: NumberFormat;
  decimals?: number;
  legend?: boolean | 'auto' | 'true' | 'false';
}

export const UF_MAP = 'archboard-br-uf';
registerMap(UF_MAP, brUf);

// Cada GeoJSON de município informado pelo hospedeiro é registrado uma vez, com nome próprio.
const registered = new WeakMap<object, string>();
let next = 0;
function municipalMap(geo: object): string {
  let name = registered.get(geo);
  if (!name) {
    name = `archboard-br-municipios-${++next}`;
    registerMap(name, geo);
    registered.set(geo, name);
  }
  return name;
}

/** Cor intermediária entre duas cores hexadecimais (#rrggbb). */
export function mix(a: string, b: string, t: number): string {
  const p = (h: string) => { const x = h.length === 4 ? h.replace(/^#(.)(.)(.)$/, '#$1$1$2$2$3$3') : h; return [1, 3, 5].map((i) => parseInt(x.slice(i, i + 2), 16)); };
  const [ra, ga, ba] = p(a); const [rb, gb, bb] = p(b);
  const c = (u: number, v: number) => Math.round(u + (v - u) * t).toString(16).padStart(2, '0');
  return `#${c(ra!, rb!)}${c(ga!, gb!)}${c(ba!, bb!)}`;
}

export interface MapRegion { code: string; source: unknown; value: number }

export function mapRegions(rows: readonly Readonly<Record<string, unknown>>[], regionField: string, valueField: string, level: 'uf' | 'municipio'): MapRegion[] {
  const byCode = new Map<string, MapRegion>();
  for (const r of rows) {
    const code = regionCode(r[regionField], level);
    const n = toNumber(r[valueField]);
    if (!code || n === null) continue;
    const prev = byCode.get(code);
    byCode.set(code, { code, source: prev?.source ?? r[regionField], value: (prev?.value ?? 0) + n });
  }
  return [...byCode.values()];
}

function Choropleth({ props, data, size, theme, emit }: WidgetRenderProps<ChoroplethProps>) {
  const { locale, i18n, geojson } = useArchBoard();
  const level = props.level === 'municipio' ? 'municipio' : 'uf';
  const regionField = fieldOf(data, 'region')!;
  const valueField = fieldOf(data, 'value')!;
  const muni = geojson['br-municipios'];
  const mapName = level === 'uf' ? UF_MAP : muni ? municipalMap(muni) : null;
  const regions = useMemo(() => mapRegions(data.rows ?? [], regionField, valueField, level), [data.rows, regionField, valueField, level]);
  const fmtOpts = { format: props.format, decimals: props.decimals, unit: unitOf(data, valueField) };
  const fmt = (v: unknown) => formatNumber(v, fmtOpts, locale);
  const values = regions.map((r) => r.value);
  const min = values.length ? Math.min(...values) : 0;
  const max = values.length ? Math.max(...values) : 0;
  const legend = showLegend(props.legend ?? 'true', 2);
  const start = mix(theme.tokens.body, theme.palette[0] ?? theme.tokens.primary, 0.15);
  const end = theme.palette[0] ?? theme.tokens.primary;

  const option = useMemo(() => ({
    tooltip: { trigger: 'item', formatter: (p: { name: string; value: number }) => `${(level === 'uf' ? ufName(p.name) : undefined) ?? p.name}: ${Number.isFinite(p.value) ? fmt(p.value) : '—'}` },
    visualMap: { show: legend, min, max: max === min ? min + 1 : max, left: 0, bottom: 0, calculable: false, orient: 'horizontal', itemWidth: 10, itemHeight: 80,
      inRange: { color: [start, end] }, formatter: (v: number) => fmt(v), textStyle: { color: theme.tokens.dimmed } },
    series: [{ type: 'map', map: mapName, nameProperty: 'codarea', roam: false, selectedMode: false,
      itemStyle: { areaColor: theme.tokens.hover, borderColor: theme.tokens.surface, borderWidth: 0.5 },
      emphasis: { label: { show: false }, itemStyle: { areaColor: theme.tokens.primary } },
      data: regions.map((r) => ({ name: r.code, value: r.value })) }],
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }), [regions, mapName, legend, min, max, start, end, theme, level, locale, props.format, props.decimals]);

  const title = props.title ? resolveText(props.title, i18n) : i18n.t('widget.tipo.choropleth-br');
  const summary = i18n.t('widget.grafico.resumo', { title, n: regions.length, max: values.length ? fmt(max) : '—', min: values.length ? fmt(min) : '—' });
  const onClick = (p: ChartClick) => {
    const r = regions.find((x) => x.code === p.name);
    if (r) emit('select', { field: regionField, value: r.source });
  };
  const titleH = props.title ? 24 : 0;
  const width = Math.max(0, size.width - 16);
  const height = Math.max(0, size.height - titleH - 16 - 18);

  return (
    <Stack gap={0} h="100%" p={8}>
      <Titulo text={props.title} theme={theme} />
      {mapName
        ? <div role="img" aria-label={summary} data-chart="choropleth-br">
            {width > 0 && height > 0 && <EChart option={option} theme={theme.chart} width={width} height={height} onClick={onClick} />}
          </div>
        : <Center style={{ flex: 1 }}><Text size="sm" ta="center" style={{ color: theme.tokens.dimmed }}>{i18n.t('widget.mapa.sem-recorte')}</Text></Center>}
      <Text size="xs" ta="right" style={{ color: theme.tokens.dimmed, lineHeight: '18px' }}>{i18n.t('widget.mapa.fonte')}</Text>
    </Stack>
  );
}

export const choroplethBr = catalogWidget<ChoroplethProps>({
  type: 'choropleth-br',
  category: 'map',
  icon: 'map',
  defaultSize: { grid: { w: 12, h: 18 }, canvas: { w: 480, h: 480 } },
  minSize: { grid: { w: 6, h: 10 }, canvas: { w: 240, h: 240 } },
  defaultProps: { level: 'uf', format: 'number', legend: 'true' },
  roles: [role('region', 'dimension', true), role('value', 'measure', true)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals,
    { path: 'level', label: 'widget.config.recorte', kind: 'select', options: [{ value: 'uf', label: 'widget.mapa.uf' }, { value: 'municipio', label: 'widget.mapa.municipio' }] },
    { path: 'legend', label: 'widget.config.legenda', kind: 'select', options: [
      { value: 'auto', label: 'widget.legenda.auto' }, { value: 'true', label: 'widget.legenda.true' }, { value: 'false', label: 'widget.legenda.false' }] }],
  events: [SELECT_EVENT],
  render: Choropleth,
});
