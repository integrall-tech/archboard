// Editores de campo customizado do pacote (RFC-003, seção 3): as abas e páginas das estruturas e as
// colunas da tabela. O hospedeiro registra os dele no provider (`fieldEditors`).
import { ActionIcon, Button, ColorInput, Group, NumberInput, SegmentedControl, Select, Stack, TextInput } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { FieldEditor, FieldEditorProps } from '../../contrato/widget';
import { SeletorDeArquivo } from './SeletorDeArquivo';

type Row = Record<string, string | undefined>;

function ListaDeLinhas({ value, onChange, columns, newRow, add }: {
  value: unknown; onChange: (v: Row[]) => void; columns: { key: string; label: string; options?: { value: string; label: string }[] }[];
  newRow: (rows: Row[]) => Row; add: string;
}) {
  const { i18n } = useArchBoard();
  const rows: Row[] = Array.isArray(value) ? (value as Row[]) : [];
  const set = (i: number, key: string, v: string | undefined) =>
    onChange(rows.map((r, j) => (j === i ? (() => { const n = { ...r }; if (v === undefined || v === '') delete n[key]; else n[key] = v; return n; })() : r)));
  return (
    <Stack gap={4}>
      {rows.map((r, i) => (
        <Group key={i} gap={4} wrap="nowrap">
          {columns.map((c) => c.options
            ? <Select key={c.key} size="xs" style={{ flex: 1 }} aria-label={`${c.label} ${i + 1}`} data={c.options} clearable
                value={r[c.key] ?? null} onChange={(v) => set(i, c.key, v ?? undefined)} />
            : <TextInput key={c.key} size="xs" style={{ flex: 1 }} aria-label={`${c.label} ${i + 1}`} placeholder={c.label}
                defaultValue={r[c.key] ?? ''} onBlur={(e) => { if ((r[c.key] ?? '') !== e.currentTarget.value) set(i, c.key, e.currentTarget.value); }} />)}
          <ActionIcon variant="subtle" size="sm" aria-label={i18n.t('editor.form.remover-linha', { n: i + 1 })}
            onClick={() => onChange(rows.filter((_, j) => j !== i))}><span aria-hidden>✕</span></ActionIcon>
        </Group>
      ))}
      <Button size="compact-xs" variant="subtle" onClick={() => onChange([...rows, newRow(rows)])}>{add}</Button>
    </Stack>
  );
}

/** Abas (`tabs`) ou páginas (`pages`): chave estável e rótulo. A chave é o slot dos filhos (ADR-022). */
const StructureSlots: FieldEditor = ({ value, onChange }: FieldEditorProps) => {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  return (
    <ListaDeLinhas value={value} onChange={onChange} add={t('editor.form.adicionar-slot')}
      columns={[{ key: 'key', label: t('editor.form.chave') }, { key: 'label', label: t('editor.form.rotulo') }]}
      newRow={(rows) => { let n = rows.length + 1; while (rows.some((r) => r.key === `s${n}`)) n++; return { key: `s${n}`, label: `${n}` }; }} />
  );
};

/** Colunas da tabela: campo, rótulo e formato. */
const TableColumns: FieldEditor = ({ value, onChange }: FieldEditorProps) => {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const formats = (['number', 'integer', 'currency', 'percent', 'compact'] as const).map((f) => ({ value: f, label: t(`widget.formato.${f}`) }));
  return (
    <ListaDeLinhas value={value} onChange={onChange} add={t('editor.form.adicionar-coluna')}
      columns={[{ key: 'field', label: t('editor.form.campo') }, { key: 'label', label: t('editor.form.rotulo') }, { key: 'format', label: t('editor.form.formato'), options: formats }]}
      newRow={() => ({ field: '' })} />
  );
};

/**
 * Preenchimento do `backdrop` (e do fundo do painel): cor sólida ou gradiente linear de duas cores com
 * ângulo (RFC-003, seção 4.1).
 */
const Preenchimento: FieldEditor = ({ value, onChange }: FieldEditorProps) => {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const grad = value && typeof value === 'object' ? (value as { angle?: number; stops?: string[] }) : null;
  const cor1 = grad ? grad.stops?.[0] ?? '#0b1d2a' : typeof value === 'string' ? value : '#081318';
  const cor2 = grad?.stops?.[1] ?? '#081318';
  const angulo = grad?.angle ?? 135;
  const gravar = (tipo: string, a: string, b: string, ang: number) =>
    onChange(tipo === 'linear' ? { type: 'linear', angle: ang, stops: [a, b] } : a);
  return (
    <Stack gap={4}>
      <SegmentedControl size="xs" value={grad ? 'linear' : 'solid'} onChange={(v) => gravar(v, cor1, cor2, angulo)}
        data={[{ value: 'solid', label: t('editor.preenchimento.solido') }, { value: 'linear', label: t('editor.preenchimento.gradiente') }]} />
      <ColorInput size="xs" format="hex" label={grad ? t('editor.preenchimento.cor-inicial') : t('editor.preenchimento.cor')} value={cor1}
        eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }} onChangeEnd={(v) => gravar(grad ? 'linear' : 'solid', v, cor2, angulo)} />
      {grad && (
        <>
          <ColorInput size="xs" format="hex" label={t('editor.preenchimento.cor-final')} value={cor2}
            eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }} onChangeEnd={(v) => gravar('linear', cor1, v, angulo)} />
          <NumberInput size="xs" min={0} max={360} label={t('editor.preenchimento.angulo')} value={angulo}
            onChange={(v) => typeof v === 'number' && gravar('linear', cor1, cor2, v)} />
        </>
      )}
    </Stack>
  );
};

export const BUILTIN_FIELD_EDITORS: Readonly<Record<string, FieldEditor>> = {
  asset: SeletorDeArquivo,
  fill: Preenchimento,
  'structure-slots': StructureSlots,
  'table-columns': TableColumns,
};
