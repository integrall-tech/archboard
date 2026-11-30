// Variáveis globais (tarefa 2.4; RFC-004, seção 1.1): chave, tipo, rótulo, valor padrão, origem pela URL
// e opções. A chave não muda depois de criada: as referências `{{chave}}` continuam valendo.
import { useMemo, useState } from 'react';
import { ActionIcon, Button, Group, Modal, NumberInput, Select, Stack, Switch, Text, TextInput } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardVariable } from '../modelo';
import { periodOptions } from '../visualizador/filtros';
import { addVariable, removeVariable, updateVariable } from './comandos';
import { useStrongColor } from './cores';
import type { EditorStore } from './store';

export const VARIABLE_TYPES = ['string', 'number', 'boolean', 'date', 'dateRange', 'list'] as const;
const KEY = /^[A-Za-z_][A-Za-z0-9_]*$/;

interface Option { value: string; label: string }
interface Form { key: string; label: string; type: string; def: unknown; url: boolean; options: Option[] }

/** Quantos widgets usam `{{chave}}` nos parâmetros ou nas props. */
export function usageCount(doc: Dashboard, key: string): number {
  const ref = `{{${key}}}`;
  return (doc.widgets ?? []).filter((w) => JSON.stringify([w.data?.params, w.props]).includes(ref)).length;
}

const toForm = (v?: DashboardVariable): Form => ({
  key: v?.key ?? '',
  label: typeof v?.label === 'string' ? v.label : '',
  type: v?.type ?? 'string',
  def: v?.default,
  url: v?.source === 'url',
  options: Array.isArray(v?.options) ? (v!.options as Option[]).map((o) => ({ value: String(o.value), label: String(o.label ?? o.value) })) : [],
});

function fromForm(f: Form, base?: DashboardVariable): DashboardVariable {
  const v: DashboardVariable = { ...(base ?? {}), key: f.key.trim(), type: f.type };
  const set = (k: string, val: unknown) => { if (val === undefined || val === '' || (Array.isArray(val) && val.length === 0)) delete v[k]; else v[k] = val; };
  set('label', f.label.trim());
  set('default', f.type === 'list' && typeof f.def === 'string' ? f.def.split(',').map((s) => s.trim()).filter(Boolean) : f.def);
  set('source', f.url ? 'url' : undefined);
  set('options', f.options.filter((o) => o.value.trim() !== '').map((o) => ({ value: f.type === 'number' ? Number(o.value) : o.value.trim(), label: o.label.trim() || o.value.trim() })));
  return v;
}

export function Variaveis({ store, doc, chrome }: { store: EditorStore; doc: Dashboard; chrome: ThemeTokens }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const [editing, setEditing] = useState<{ original?: DashboardVariable } | null>(null);
  const vars = doc.variables ?? [];
  return (
    <Stack gap="xs" data-testid="variables">
      {vars.length === 0 && <Text size="sm" style={{ color: chrome.dimmed }}>{t('editor.variaveis.nenhuma')}</Text>}
      {vars.map((v) => {
        const n = usageCount(doc, v.key);
        return (
          <Group key={v.key} gap={4} wrap="nowrap" data-variable={v.key}>
            <Stack gap={0} style={{ flex: 1, minWidth: 0 }}>
              <Text size="sm" style={{ fontFamily: 'monospace' }} truncate>{v.key}</Text>
              <Text size="xs" style={{ color: chrome.dimmed }} truncate>
                {t(`editor.variaveis.tipo.${v.type}`)}{v.default !== undefined ? ` · ${typeof v.default === 'object' ? JSON.stringify(v.default) : String(v.default)}` : ''}
                {' · '}{t('editor.variaveis.uso', { n })}
              </Text>
            </Stack>
            <ActionIcon variant="subtle" size="sm" aria-label={t('editor.variaveis.editar', { key: v.key })} onClick={() => setEditing({ original: v })}><span aria-hidden>✎</span></ActionIcon>
            <ActionIcon variant="subtle" size="sm" color="red" aria-label={t('editor.variaveis.excluir', { key: v.key })}
              onClick={() => store.execute(removeVariable(v.key))}><span aria-hidden>✕</span></ActionIcon>
          </Group>
        );
      })}
      <Button size="xs" variant="light" onClick={() => setEditing({})}>{t('editor.variaveis.nova')}</Button>
      {editing && (
        <FormVariavel dimmed={chrome.dimmed} original={editing.original} existing={vars.map((v) => v.key)} onClose={() => setEditing(null)}
          onSave={(v) => {
            store.execute(editing.original ? updateVariable(editing.original.key, v) : addVariable(v));
            setEditing(null);
          }} />
      )}
    </Stack>
  );
}

function FormVariavel({ dimmed, original, existing, onClose, onSave }: {
  dimmed: string; original?: DashboardVariable; existing: readonly string[]; onClose: () => void; onSave: (v: DashboardVariable) => void;
}) {
  const { i18n, locale } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [f, setF] = useState<Form>(() => toForm(original));
  const set = (patch: Partial<Form>) => setF((x) => ({ ...x, ...patch }));
  const periods = useMemo(() => periodOptions(new Date(), locale, t), [locale, t]);
  const keyError = !original && (f.key.trim() === '' ? t('editor.variaveis.erro.chave-vazia')
    : !KEY.test(f.key.trim()) ? t('editor.variaveis.erro.chave-formato')
      : existing.includes(f.key.trim()) ? t('editor.variaveis.erro.chave-repetida') : null);
  const listDefault = Array.isArray(f.def) ? f.def.join(', ') : typeof f.def === 'string' ? f.def : '';

  return (
    <Modal opened onClose={onClose} title={t(original ? 'editor.variaveis.titulo-editar' : 'editor.variaveis.titulo-nova')}
      styles={{ content: { ['--mantine-color-dimmed' as string]: dimmed } }}>
      <Stack gap="sm" data-testid="variable-form">
        <TextInput label={t('editor.variaveis.chave')} value={f.key} disabled={!!original} error={keyError || undefined}
          description={original ? t('editor.variaveis.chave-fixa') : undefined} onChange={(e) => set({ key: e.currentTarget.value })} />
        <TextInput label={t('editor.variaveis.rotulo')} value={f.label} onChange={(e) => set({ label: e.currentTarget.value })} />
        <Select label={t('editor.variaveis.tipo-campo')} value={f.type} allowDeselect={false}
          data={VARIABLE_TYPES.map((v) => ({ value: v, label: t(`editor.variaveis.tipo.${v}`) }))}
          onChange={(v) => v && set({ type: v, def: undefined })} />
        {f.type === 'number' ? <NumberInput label={t('editor.variaveis.padrao')} value={typeof f.def === 'number' ? f.def : ''}
            onChange={(v) => set({ def: typeof v === 'number' ? v : undefined })} />
          : f.type === 'boolean' ? <Switch label={t('editor.variaveis.padrao')} checked={f.def === true} onChange={(e) => set({ def: e.currentTarget.checked })} />
            : f.type === 'dateRange' ? <Select label={t('editor.variaveis.padrao')} data={periods} clearable
                value={typeof f.def === 'string' ? f.def : null} onChange={(v) => set({ def: v ?? undefined })} />
              : <TextInput label={t('editor.variaveis.padrao')} value={f.type === 'list' ? listDefault : typeof f.def === 'string' ? f.def : ''}
                  description={f.type === 'list' ? t('editor.variaveis.lista-dica') : f.type === 'date' ? t('editor.variaveis.data-dica') : undefined}
                  onChange={(e) => set({ def: e.currentTarget.value === '' ? undefined : e.currentTarget.value })} />}
        <Switch label={t('editor.variaveis.url')} checked={f.url} onChange={(e) => set({ url: e.currentTarget.checked })} />
        <Stack gap={4}>
          <Text size="sm" fw={500}>{t('editor.variaveis.opcoes')}</Text>
          {f.options.map((o, i) => (
            <Group key={i} gap={4} wrap="nowrap">
              <TextInput size="xs" style={{ flex: 1 }} aria-label={t('editor.variaveis.opcao-valor', { n: i + 1 })} placeholder={t('editor.variaveis.valor')}
                value={o.value} onChange={(e) => { const value = e.currentTarget.value; set({ options: f.options.map((x, j) => (j === i ? { ...x, value } : x)) }); }} />
              <TextInput size="xs" style={{ flex: 1 }} aria-label={t('editor.variaveis.opcao-rotulo', { n: i + 1 })} placeholder={t('editor.variaveis.rotulo')}
                value={o.label} onChange={(e) => { const label = e.currentTarget.value; set({ options: f.options.map((x, j) => (j === i ? { ...x, label } : x)) }); }} />
              <ActionIcon variant="subtle" size="sm" aria-label={t('editor.variaveis.opcao-remover', { n: i + 1 })}
                onClick={() => set({ options: f.options.filter((_, j) => j !== i) })}><span aria-hidden>✕</span></ActionIcon>
            </Group>
          ))}
          <Button size="compact-xs" variant="subtle" onClick={() => set({ options: [...f.options, { value: '', label: '' }] })}>{t('editor.variaveis.opcao-nova')}</Button>
        </Stack>
        <Group justify="flex-end" gap="xs">
          <Button size="xs" variant="default" onClick={onClose}>{t('editor.cancelar')}</Button>
          <Button size="xs" color={strong} autoContrast disabled={!!keyError} onClick={() => onSave(fromForm(f, original))}>{t('editor.salvar')}</Button>
        </Group>
      </Stack>
    </Modal>
  );
}
