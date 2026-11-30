// Barra de filtros do visualizador (tarefa 3.7; spec viewer, "Barra de filtros"; RFC-004, seção 1.2).
// Um controle por item de `filters`, conforme o tipo da variável e as `options` dela. O controle grava
// a escolha do usuário, que vale sobre as outras origens, só nesta instância.
import { MultiSelect, NumberInput, Select, Switch, TextInput } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { Dashboard, DashboardVariable } from '../modelo';
import { DATE_RANGE_PRESETS, monthRange, toDateRange, type DateRange } from './periodo';

export interface Option { value: string; label: string }

/** Opções declaradas na variável (`options`), normalizadas. */
export function optionsOf(v: DashboardVariable): Option[] | undefined {
  if (!Array.isArray(v.options)) return undefined;
  const out: Option[] = [];
  for (const o of v.options as unknown[]) {
    if (o && typeof o === 'object' && 'value' in o) {
      const { value, label } = o as { value: unknown; label?: unknown };
      out.push({ value: String(value), label: typeof label === 'string' ? label : String(value) });
    }
  }
  return out;
}

const sameRange = (a: DateRange | undefined, b: unknown) =>
  !!a && !!b && typeof b === 'object' && (b as DateRange).inicio === a.inicio && (b as DateRange).fim === a.fim;

/** Presets e os últimos 12 meses, com o rótulo no idioma do provider. */
export function periodOptions(today: Date, locale: string, t: (k: string) => string): Option[] {
  const fmt = new Intl.DateTimeFormat(locale, { month: 'long', year: 'numeric' });
  const months: Option[] = [];
  for (let i = 0; i < 12; i++) {
    const d = new Date(today.getFullYear(), today.getMonth() - i, 1);
    const label = fmt.format(d);
    months.push({ value: `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`, label: label.charAt(0).toLocaleUpperCase(locale) + label.slice(1) });
  }
  return [...DATE_RANGE_PRESETS.map((p) => ({ value: p, label: t(`periodo.${p}`) })), ...months];
}

interface Props {
  doc: Dashboard;
  values: Readonly<Record<string, unknown>>;
  /** Valor bruto que venceu (ex.: "thisMonth"), para mostrar a opção escolhida. */
  raw: Readonly<Record<string, unknown>>;
  setVariable: (key: string, value: unknown) => void;
  today: Date;
}

export function BarraDeFiltros({ doc, values, raw, setVariable, today }: Props) {
  const { i18n, locale } = useArchBoard();
  const variables = new Map((doc.variables ?? []).map((v) => [v.key, v]));

  return (
    <>
      {(doc.filters ?? []).map((f) => {
        const v = variables.get(f.variable);
        if (!v) return null;
        const label = typeof v.label === 'string' ? v.label : v.key;
        const common = { label, size: 'xs' as const, 'data-testid': `filter-${f.id}` };
        const current = values[v.key];
        const options = optionsOf(v);

        if (v.type === 'dateRange') {
          const opts = periodOptions(today, locale, i18n.t);
          // A opção escolhida, venha de onde vier; sem ela (ex.: objeto do hospedeiro), a que dá o mesmo período.
          const selected = opts.find((o) => o.value === raw[v.key])?.value
            ?? opts.find((o) => sameRange(toDateRange(o.value, today), current))?.value ?? null;
          return <Select key={f.id} {...common} data={opts} value={selected} allowDeselect={false} onChange={(x) => x && setVariable(v.key, x)} />;
        }
        if (v.type === 'list' && options) {
          const sel = Array.isArray(current) ? current.map(String) : [];
          return <MultiSelect key={f.id} {...common} data={options} value={sel} placeholder={sel.length === 0 ? i18n.t('filtro.todos') : undefined}
            onChange={(x) => setVariable(v.key, x)} />;
        }
        if (options) {
          return <Select key={f.id} {...common} data={options} value={current === undefined ? null : String(current)} allowDeselect={false}
            onChange={(x) => x !== null && setVariable(v.key, v.type === 'number' ? Number(x) : x)} />;
        }
        if (v.type === 'boolean') {
          return <Switch key={f.id} label={label} size="xs" data-testid={`filter-${f.id}`} checked={current === true}
            onChange={(e) => setVariable(v.key, e.currentTarget.checked)} />;
        }
        if (v.type === 'number') {
          return <NumberInput key={f.id} {...common} value={typeof current === 'number' ? current : ''}
            onChange={(x) => setVariable(v.key, typeof x === 'number' ? x : undefined)} />;
        }
        return <TextInput key={f.id} {...common} type={v.type === 'date' ? 'date' : 'text'} value={typeof current === 'string' ? current : ''}
          onChange={(e) => setVariable(v.key, e.currentTarget.value || undefined)} />;
      })}
    </>
  );
}
