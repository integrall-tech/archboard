// Controles (RFC-003, seção 4.1; spec widgets, "Controles"): select, date-range, search, button e
// switch. O controle não lê nem grava variável direto: recebe o valor atual em `value` e as opções em
// `options` (o visualizador preenche a partir de `variable`) e emite `change` com o valor novo.
import { useEffect, useRef, useState } from 'react';
import { Button, Center, MultiSelect, Select, Stack, Switch, TextInput } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { ConfigField, EventSpec, I18nText, WidgetRenderProps } from '../../contrato/widget';
import { catalogWidget } from '../comum/definir';
import { periodOptions, type Option } from '../../visualizador/filtros';

export interface ControlProps {
  /** Variável ligada; o visualizador preenche `value` e `options` a partir dela. */
  variable?: string;
  label?: I18nText;
  /** Valor atual da variável (preenchido pelo visualizador; no `button`, o valor fixo a gravar). */
  value?: unknown;
  options?: readonly Option[];
  multiple?: boolean;
  placeholder?: I18nText;
}

/** Espera, em ms, entre a última tecla do `search` e a gravação (RFC-003, seção 4.1). */
export const SEARCH_DEBOUNCE_MS = 300;

const CHANGE: EventSpec = { name: 'change', label: 'widget.evento.change' };
const CLICK: EventSpec = { name: 'click', label: 'widget.evento.click' };
const F = {
  variable: { path: 'variable', label: 'widget.config.variavel', kind: 'variable' } as ConfigField,
  label: { path: 'label', label: 'widget.config.rotulo', kind: 'text' } as ConfigField,
};

function useLabel(props: ControlProps): string | undefined {
  const { i18n } = useArchBoard();
  return props.label ? resolveText(props.label, i18n) : props.variable;
}

function Wrap({ children }: { children: React.ReactNode }) {
  return <Stack justify="center" h="100%" p="sm">{children}</Stack>;
}

function SelectControl({ props, emit }: WidgetRenderProps<ControlProps>) {
  const label = useLabel(props);
  const data = [...(props.options ?? [])];
  if (props.multiple) {
    const value = Array.isArray(props.value) ? props.value.map(String) : [];
    return <Wrap><MultiSelect label={label} size="xs" data={data} value={value} onChange={(x) => emit('change', x)} /></Wrap>;
  }
  const value = props.value === undefined || props.value === null ? null : String(props.value);
  return <Wrap><Select label={label} size="xs" data={data} value={value} clearable onChange={(x) => emit('change', x ?? undefined)} /></Wrap>;
}

function DateRangeControl({ props, emit }: WidgetRenderProps<ControlProps>) {
  const { locale, i18n } = useArchBoard();
  const label = useLabel(props);
  const data = periodOptions(new Date(), locale, i18n.t);
  const value = typeof props.value === 'string' && data.some((o) => o.value === props.value) ? props.value : null;
  return <Wrap><Select label={label} size="xs" data={data} value={value} allowDeselect={false} onChange={(x) => x && emit('change', x)} /></Wrap>;
}

function SearchControl({ props, emit }: WidgetRenderProps<ControlProps>) {
  const { i18n } = useArchBoard();
  const label = useLabel(props);
  const external = typeof props.value === 'string' ? props.value : '';
  const [text, setText] = useState(external);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  // Valor que mudou fora (outro controle, hospedeiro): mostra, salvo enquanto a pessoa digita.
  useEffect(() => { if (!timer.current) setText(external); }, [external]);
  useEffect(() => () => { if (timer.current) clearTimeout(timer.current); }, []);
  const onChange = (v: string) => {
    setText(v);
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(() => { timer.current = null; emit('change', v === '' ? undefined : v); }, SEARCH_DEBOUNCE_MS);
  };
  return (
    <Wrap>
      <TextInput type="search" label={label} size="xs" value={text} placeholder={props.placeholder ? resolveText(props.placeholder, i18n) : undefined}
        onChange={(e) => onChange(e.currentTarget.value)} />
    </Wrap>
  );
}

function ButtonControl({ props, emit }: WidgetRenderProps<ControlProps>) {
  const label = useLabel(props);
  // Com variável, grava o valor fixo; sem, só emite `click` para o blueprint.
  return <Center h="100%" p="sm"><Button size="xs" onClick={() => (props.variable ? emit('change', props.value) : emit('click'))}>{label}</Button></Center>;
}

function SwitchControl({ props, emit }: WidgetRenderProps<ControlProps>) {
  const label = useLabel(props);
  return <Wrap><Switch label={label} size="sm" checked={props.value === true} onChange={(e) => emit('change', e.currentTarget.checked)} /></Wrap>;
}

const base = {
  category: 'control' as const,
  defaultSize: { grid: { w: 6, h: 4 }, canvas: { w: 280, h: 72 } },
  minSize: { grid: { w: 3, h: 3 }, canvas: { w: 120, h: 48 } },
};

export const controlWidgets = [
  catalogWidget<ControlProps>({ ...base, type: 'select', icon: 'select', defaultProps: { multiple: false },
    fields: [F.variable, F.label, { path: 'multiple', label: 'widget.config.multipla', kind: 'boolean' }], events: [CHANGE], render: SelectControl }),
  catalogWidget<ControlProps>({ ...base, type: 'date-range', icon: 'calendar', defaultProps: {},
    fields: [F.variable, F.label], events: [CHANGE], render: DateRangeControl }),
  catalogWidget<ControlProps>({ ...base, type: 'search', icon: 'search', defaultProps: {},
    fields: [F.variable, F.label, { path: 'placeholder', label: 'widget.config.dica', kind: 'text' }], events: [CHANGE], render: SearchControl }),
  catalogWidget<ControlProps>({ ...base, type: 'button', icon: 'button', defaultProps: {},
    fields: [F.label, F.variable, { path: 'value', label: 'widget.config.valor', kind: 'text' }], events: [CHANGE, CLICK], render: ButtonControl }),
  catalogWidget<ControlProps>({ ...base, type: 'switch', icon: 'switch', defaultProps: {},
    fields: [F.variable, F.label], events: [CHANGE], render: SwitchControl }),
] as const;
