// Campo do painel direito gerado do `configSchema` (tarefa 4.1; RFC-003, seção 3). Texto grava ao sair
// do campo ou com Enter (um passo de desfazer por edição); os demais gravam ao mudar.
import { useEffect, useState } from 'react';
import { ColorInput, NumberInput, Select, Switch, Text, TextInput } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { ConfigField } from '../../contrato/widget';
import { BUILTIN_FIELD_EDITORS } from './editores';

interface Props {
  field: ConfigField;
  /** Valor gravado nas props (sem o padrão). */
  value: unknown;
  /** Valor padrão da definição, mostrado quando não há valor gravado. */
  fallback: unknown;
  onChange: (value: unknown) => void;
  widget: { type: string; props: Readonly<Record<string, unknown>> };
  /** Campos dos dados ligados (`kind: "field"`). */
  fields?: readonly string[];
  /** Variáveis globais do painel (`kind: "variable"`). */
  variables?: readonly { key: string; label?: unknown }[];
}

/** Texto livre: grava ao sair ou com Enter; texto vazio volta ao padrão. */
function TextoGravado({ label, value, onCommit }: { label: string; value: string; onCommit: (v: string | undefined) => void }) {
  const [draft, setDraft] = useState(value);
  useEffect(() => setDraft(value), [value]);
  const commit = () => { if (draft !== value) onCommit(draft === '' ? undefined : draft); };
  return <TextInput size="xs" label={label} value={draft} onChange={(e) => setDraft(e.currentTarget.value)} onBlur={commit}
    onKeyDown={(e) => { if (e.key === 'Enter') commit(); }} />;
}

export function CampoConfig({ field, value, fallback, onChange, widget, fields, variables }: Props) {
  const { i18n, fieldEditors } = useArchBoard();
  const label = resolveText(field.label, i18n);
  const current = value === undefined ? fallback : value;
  const options = (field.options ?? []).map((o) => ({ value: o.value, label: resolveText(o.label, i18n) }));

  switch (field.kind) {
    case 'text':
      return <TextoGravado label={label} value={typeof current === 'string' ? current : current && typeof current === 'object' ? resolveText(current as Record<string, string>, i18n) : ''}
        onCommit={onChange} />;
    case 'number':
      return <NumberInput size="xs" label={label} value={typeof current === 'number' ? current : ''}
        onChange={(v) => onChange(typeof v === 'number' ? v : undefined)} />;
    case 'boolean':
      return <Switch size="sm" label={label} checked={current === true} onChange={(e) => onChange(e.currentTarget.checked)} />;
    case 'select':
    case 'format':
      return <Select size="xs" label={label} data={options} value={current === undefined || current === null ? null : String(current)}
        clearable onChange={(v) => onChange(v ?? undefined)} />;
    case 'color':
      return <ColorInput size="xs" label={label} value={typeof current === 'string' ? current : ''} format="hex"
        eyeDropperButtonProps={{ 'aria-label': i18n.t('editor.estilo.conta-gotas') }}
        onChangeEnd={(v) => onChange(v || undefined)} />;
    case 'field':
      return <Select size="xs" label={label} data={[...(fields ?? [])]} value={typeof current === 'string' ? current : null}
        clearable searchable onChange={(v) => onChange(v ?? undefined)} />;
    case 'variable':
      return <Select size="xs" label={label} clearable value={typeof current === 'string' ? current : null}
        data={(variables ?? []).map((v) => ({ value: v.key, label: typeof v.label === 'string' && v.label ? `${v.label} · ${v.key}` : v.key }))}
        onChange={(v) => onChange(v ?? undefined)} />;
    case 'custom': {
      const Editor = (field.editor && (fieldEditors[field.editor] ?? BUILTIN_FIELD_EDITORS[field.editor])) || null;
      return (
        <div>
          <Text size="xs" fw={500} mb={4}>{label}</Text>
          {Editor
            ? <Editor value={current} onChange={onChange} field={field} widget={widget} />
            : <Text size="xs" role="alert">{i18n.t('editor.form.editor-ausente', { editor: field.editor ?? '' })}</Text>}
        </div>
      );
    }
    default:
      return null;
  }
}
