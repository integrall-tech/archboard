// Tema do ECharts derivado dos tokens do hospedeiro e da paleta do painel (ADR-020). Objeto de tema
// do ECharts, passado a echarts.init; o fundo fica transparente para herdar o do cartão.
import type { TableTheme, ThemeTokens } from '../contrato/widget';

export function chartTheme(t: ThemeTokens, palette: readonly string[]): Record<string, unknown> {
  const text = { color: t.text, fontFamily: t.fontFamily, fontSize: t.fontSize };
  const axis = {
    axisLine: { lineStyle: { color: t.border } },
    axisTick: { lineStyle: { color: t.border } },
    axisLabel: { color: t.dimmed, fontFamily: t.fontFamily, fontSize: t.fontSize },
    splitLine: { lineStyle: { color: t.grid } },
    nameTextStyle: { color: t.dimmed, fontFamily: t.fontFamily },
  };
  return {
    color: [...palette],
    backgroundColor: 'transparent',
    textStyle: text,
    title: { textStyle: { ...text, fontWeight: 600 }, subtextStyle: { color: t.dimmed, fontFamily: t.fontFamily } },
    legend: { textStyle: text, inactiveColor: t.border, pageTextStyle: { color: t.dimmed }, pageIconColor: t.text, pageIconInactiveColor: t.border },
    tooltip: { backgroundColor: t.surface, borderColor: t.border, textStyle: text },
    axisPointer: { lineStyle: { color: t.dimmed }, crossStyle: { color: t.dimmed } },
    categoryAxis: axis,
    valueAxis: axis,
    timeAxis: axis,
    logAxis: axis,
    radar: { axisName: { color: t.dimmed }, axisLine: { lineStyle: { color: t.grid } }, splitLine: { lineStyle: { color: t.grid } }, splitArea: { show: false } },
    gauge: { title: { color: t.dimmed }, detail: { color: t.text }, axisLabel: { color: t.dimmed }, splitLine: { lineStyle: { color: t.border } } },
    visualMap: { textStyle: text },
    funnel: { label: { color: t.text } },
    pie: { label: { color: t.text } },
  };
}

export function tableTheme(t: ThemeTokens): TableTheme {
  return {
    fontFamily: t.fontFamily,
    fontSize: t.fontSize,
    text: t.text,
    dimmed: t.dimmed,
    border: t.border,
    // No claro, superfície e fundo são brancos: o cabeçalho e as faixas usam o tom de hover.
    headerBackground: t.surface === t.body ? t.hover : t.surface,
    stripe: t.surface === t.body ? t.hover : t.surface,
    hover: t.grid,
  };
}
