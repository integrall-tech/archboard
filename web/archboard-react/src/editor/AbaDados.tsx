// Aba Dados do widget (tarefa 4.2; spec designer, "Datasets compatíveis com o widget"): dataset
// compatível com o contrato do widget, ligação dos campos por papel, parâmetros (valor ou {{variável}})
// e prévia das primeiras linhas, pela chamada de dados do rascunho.
import { useEffect, useState } from 'react';
import { Autocomplete, Button, Loader, MultiSelect, Select, Stack, Switch, Table, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DataResponse, DatasetInfo } from '../api/tipos';
import { resolveText } from '../contrato/texto';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { resolveParams, winningValues } from '../visualizador/variaveis';
import { updateWidget } from './comandos';
import { fieldsFor, isCompatible, switchDataset } from './compatibilidade';
import type { EditorStore } from './store';
import { ErroDoCatalogo, type DatasetsState } from './useDatasets';

/** Linhas da prévia (as primeiras). */
export const PREVIEW_ROWS = 5;

interface Props {
  store: EditorStore;
  doc: Dashboard;
  widget: DashboardWidget;
  datasets: DatasetsState;
  chrome: ThemeTokens;
  dashboardId: string;
  /** Grava o rascunho antes da prévia: o servidor só aceita dataset que o rascunho usa. */
  saveNow: () => Promise<void>;
}

export function AbaDados({ store, doc, widget, datasets, chrome, dashboardId, saveNow }: Props) {
  const { api, i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const def = registry.get(widget.type);
  const contract = def?.dataContract;
  const [preview, setPreview] = useState<{ status: 'idle' } | { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; data: DataResponse }>({ status: 'idle' });

  // Widgets sem papéis e de categorias que não leem dados (conteúdo, controle, estrutura).
  if (!contract && def && def.category !== 'table') {
    return <Text size="sm" style={{ color: chrome.dimmed }}>{t('editor.dados.nao-usa')}</Text>;
  }
  if (datasets.status === 'loading') return <Loader size="sm" aria-label={t('editor.datasets.carregando')} />;
  if (datasets.status === 'error') return <ErroDoCatalogo state={datasets} />;

  const compatible = datasets.list.filter((d) => isCompatible(contract, d));
  const current = widget.data?.dataset;
  const dataset = datasets.list.find((d) => d.key === current);
  const mapping = widget.data?.mapping ?? {};
  const params = (widget.data?.params ?? {}) as Record<string, unknown>;
  const setData = (data: DashboardWidget['data'], label = 'editor.comando.dados') =>
    store.execute(updateWidget(widget.id, { data }, label));

  const choose = (key: string | null) => {
    setPreview({ status: 'idle' });
    const d = datasets.list.find((x) => x.key === key);
    if (!d) { setData(undefined); return; }
    setData(switchDataset(contract, widget.data && { data: widget.data, dataset }, d, doc.variables));
  };
  const setMapping = (role: string, fields: string[]) => {
    const next = { ...mapping };
    if (fields.length === 0) delete next[role]; else next[role] = fields.join(',');
    setData({ ...widget.data!, mapping: next });
  };
  const setParam = (name: string, value: unknown) => {
    const next = { ...params };
    if (value === '' || value === undefined || value === null || (Array.isArray(value) && value.length === 0)) delete next[name];
    else next[name] = value;
    setData({ ...widget.data!, params: next });
  };
  const suggestions = (doc.variables ?? []).map((v) => `{{${v.key}}}`);

  const runPreview = async () => {
    if (!widget.data?.dataset) return;
    setPreview({ status: 'loading' });
    try {
      await saveNow();
      const values = Object.fromEntries(Object.entries(winningValues(doc.variables, { control: {}, host: {}, url: {} }, new Date())).map(([k, w]) => [k, w.value]));
      const data = await api.queryData({ dashboardId, widgetId: widget.id, dataset: widget.data.dataset, params: resolveParams(widget.data.params, values) });
      setPreview({ status: 'ready', data });
    } catch (error) {
      setPreview({ status: 'error', error });
    }
  };

  return (
    <Stack gap="xs" data-testid="widget-data">
      <Select size="xs" label={t('editor.dados.dataset')} searchable clearable value={current ?? null}
        description={t('editor.dados.compativeis', { n: compatible.length, total: datasets.list.length })}
        data={compatible.map((d) => ({ value: d.key, label: `${d.name} · ${d.key}` }))} onChange={choose} />
      {current && !dataset && <Text size="xs" role="alert">{t('editor.dados.dataset-ausente', { key: current })}</Text>}

      {dataset && (contract?.roles ?? []).length > 0 && (
        <Stack gap={6}>
          <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{t('editor.dados.ligacao')}</Text>
          {contract!.roles.map((role) => {
            const options = fieldsFor(role.type, dataset);
            const label = `${resolveText(role.label, i18n)}${role.required ? ' *' : ''}`;
            const value = (mapping[role.key] ?? '').split(',').map((s) => s.trim()).filter(Boolean);
            return role.multiple
              ? <MultiSelect key={role.key} size="xs" label={label} data={options} value={value} onChange={(v) => setMapping(role.key, v)} />
              : <Select key={role.key} size="xs" label={label} data={options} value={value[0] ?? null} clearable
                  onChange={(v) => setMapping(role.key, v ? [v] : [])} />;
          })}
        </Stack>
      )}

      {dataset && dataset.params.length > 0 && (
        <Stack gap={6}>
          <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{t('editor.dados.parametros')}</Text>
          {dataset.params.map((p) => (
            <CampoParametro key={`${widget.id}:${p.name}`} param={p} value={params[p.name]} suggestions={suggestions} onChange={(v) => setParam(p.name, v)} />
          ))}
        </Stack>
      )}

      {dataset && (
        <Stack gap={6}>
          <Button size="compact-xs" variant="light" onClick={() => { void runPreview(); }} loading={preview.status === 'loading'}>
            {t('editor.dados.previa')}
          </Button>
          {preview.status === 'error' && <Text size="xs" role="alert">{problemMessage(preview.error, t)}</Text>}
          {preview.status === 'ready' && (
            preview.data.rows.length === 0
              ? <Text size="xs" style={{ color: chrome.dimmed }}>{t('widget.vazio')}</Text>
              : <div style={{ overflowX: 'auto' }}>
                  <Table fz="xs" withTableBorder data-testid="data-preview">
                    <Table.Thead><Table.Tr>{preview.data.fields.map((f) => <Table.Th key={f.field}>{f.field}</Table.Th>)}</Table.Tr></Table.Thead>
                    <Table.Tbody>
                      {preview.data.rows.slice(0, PREVIEW_ROWS).map((r, i) => (
                        <Table.Tr key={i}>{preview.data.fields.map((f) => <Table.Td key={f.field}>{String(r[f.field] ?? '')}</Table.Td>)}</Table.Tr>
                      ))}
                    </Table.Tbody>
                  </Table>
                </div>
          )}
        </Stack>
      )}
    </Stack>
  );
}

type ParamInfo = DatasetInfo['params'][number];

/** Valor que é referência a variável, como `{{periodo}}`: fica como está (spec designer, "Parâmetro pelo tipo"). */
const isReference = (value: unknown) => typeof value === 'string' && /^\{\{[^{}]+\}\}$/.test(value.trim());

/** Lista gravada antes como texto ("cidade, supervisor") ou já como lista. */
const asList = (value: unknown): string[] =>
  Array.isArray(value) ? value.map(String)
    : typeof value === 'string' ? value.split(',').map((s) => s.trim()).filter(Boolean) : [];

/**
 * Campo de um parâmetro pelo tipo (spec designer, "Parâmetro pelo tipo"): lista de escolha para `string` e
 * `stringList` com opções, interruptor para `boolean`; os demais, e qualquer referência a variável, em texto.
 */
function CampoParametro({ param, value, suggestions, onChange }: {
  param: ParamInfo; value: unknown; suggestions: string[]; onChange: (value: unknown) => void;
}) {
  const label = `${param.name}${param.required ? ' *' : ''}`;
  const text = value === undefined ? '' : Array.isArray(value) ? value.join(', ') : String(value);
  // O campo acompanha o documento: valor que mudou por fora (troca de dataset, desfazer) aparece na tela.
  const [draft, setDraft] = useState(text);
  useEffect(() => { setDraft(text); }, [text]);
  const options = (param.options ?? []).map((o) => ({ value: o.value, label: o.label ?? o.value }));
  if (!isReference(value)) {
    if (param.type === 'boolean') {
      return <Switch size="xs" label={label} checked={value === true || value === 'true'}
        onChange={(e) => onChange(e.currentTarget.checked)} data-testid={`param-${param.name}`} />;
    }
    if (param.type === 'stringList' && options.length > 0) {
      return <MultiSelect size="xs" label={label} description={param.type} data={options} value={asList(value)}
        onChange={onChange} clearable data-testid={`param-${param.name}`} />;
    }
    if (param.type === 'string' && options.length > 0) {
      return <Select size="xs" label={label} description={param.type} data={options}
        value={typeof value === 'string' ? value : null} onChange={(v) => onChange(v ?? '')} clearable data-testid={`param-${param.name}`} />;
    }
  }
  return (
    <Autocomplete size="xs" label={label} description={param.type} data={suggestions} value={draft} onChange={setDraft}
      onBlur={(e) => { if (e.currentTarget.value !== text) onChange(e.currentTarget.value); }}
      onOptionSubmit={(v) => onChange(v)} data-testid={`param-${param.name}`} />
  );
}
