// Formulário de dataset (tarefa 7.2; RFC-002, seções 2 e 3): tipos `sql`, `provider` e `static`. O núcleo
// valida e devolve as violações; aqui só se monta o documento. O SQL é texto que vai para o servidor, que o
// executa em transação somente leitura com os parâmetros por bind: nada dele volta ao visualizador.
import { useState } from 'react';
import { ActionIcon, Button, Checkbox, Group, NumberInput, Select, Stack, TagsInput, Text, TextInput, Textarea, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ConnectionInfo, DatasetDocument } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { Erro } from './Erro';

/** Tipos que o núcleo executa hoje (`http` e `stream` ainda não). */
export const FORM_TYPES = ['sql', 'provider', 'static'] as const;
export const PARAM_TYPES = ['string', 'integer', 'number', 'boolean', 'date', 'dateRange', 'stringList'] as const;
export const OUTPUT_TYPES = ['string', 'number', 'integer', 'date', 'datetime', 'boolean'] as const;
export const ROLES = ['dimension', 'measure', 'time'] as const;

interface Props {
  /** Definição atual; sem ela, dataset novo. */
  initial?: DatasetDocument;
  connections: ConnectionInfo[];
  onSave: (doc: DatasetDocument) => Promise<void>;
  onCancel: () => void;
}

type Param = NonNullable<DatasetDocument['params']>[number];
type Output = NonNullable<DatasetDocument['output']>[number];

/** Remove campos vazios: o núcleo trata ausente e vazio de formas diferentes. */
function compact<T extends object>(o: T): T {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== '' && v !== undefined && v !== null)) as T;
}

export function FormDataset({ initial, connections, onSave, onCancel }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const editing = initial !== undefined;
  const [key, setKey] = useState(initial?.key ?? '');
  const [name, setName] = useState(initial?.name ?? '');
  const [type, setType] = useState<string>(initial?.type ?? 'sql');
  const [tenant, setTenant] = useState(initial?.scope?.tenant ?? 'required');
  const [user, setUser] = useState(initial?.scope?.user ?? 'none');
  const [attribute, setAttribute] = useState(initial?.scope?.attribute ?? '');
  const [bypass, setBypass] = useState<string[]>(initial?.scope?.bypassRoles ?? []);
  const [params, setParams] = useState<Param[]>(initial?.params ?? []);
  const [output, setOutput] = useState<Output[]>(initial?.output ?? []);
  const [connection, setConnection] = useState<string>(initial?.connection ?? '');
  const [sql, setSql] = useState(typeof initial?.definition?.sql === 'string' ? initial.definition.sql : '');
  const [provider, setProvider] = useState(typeof initial?.definition?.provider === 'string' ? initial.definition.provider : '');
  const [rows, setRows] = useState(initial?.type === 'static' ? JSON.stringify(initial.definition.rows ?? [], null, 2) : '[]');
  const [ttl, setTtl] = useState<number | ''>(initial?.cache?.ttlSeconds ?? '');
  const [maxRows, setMaxRows] = useState<number | ''>(initial?.limits?.maxRows ?? '');
  const [timeout, setTimeoutS] = useState<number | ''>(initial?.limits?.timeoutSeconds ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  let rowsError: string | null = null;
  let parsedRows: unknown = [];
  if (type === 'static') {
    try {
      parsedRows = JSON.parse(rows);
      if (!Array.isArray(parsedRows)) rowsError = t('telas.dataset.linhas-lista');
    } catch {
      rowsError = t('telas.dataset.linhas-json');
    }
  }

  const build = (): DatasetDocument => {
    const definition: Record<string, unknown> = type === 'sql' ? { sql } : type === 'provider' ? { provider } : { rows: parsedRows };
    const doc: DatasetDocument = {
      ...(initial ?? {}),
      key, name, type,
      scope: compact({ tenant, user, attribute: user === 'by-attribute' ? attribute : undefined, bypassRoles: bypass.length ? bypass : undefined }),
      params: params.map((p) => compact({ ...p, required: p.required || undefined })),
      output: output.map((o) => compact(o)),
      definition,
    };
    if (type === 'sql') doc.connection = connection; else delete doc.connection;
    if (ttl === '') delete doc.cache; else doc.cache = { ttlSeconds: ttl };
    const limits = compact({ maxRows: maxRows === '' ? undefined : maxRows, timeoutSeconds: timeout === '' ? undefined : timeout });
    if (Object.keys(limits).length) doc.limits = limits; else delete doc.limits;
    return doc;
  };

  const save = async () => {
    setBusy(true);
    setError(null);
    try { await onSave(build()); } catch (e) { setError(e); } finally { setBusy(false); }
  };
  const setParam = (i: number, patch: Partial<Param>) => setParams((l) => l.map((p, j) => (j === i ? { ...p, ...patch } : p)));
  const setOut = (i: number, patch: Partial<Output>) => setOutput((l) => l.map((o, j) => (j === i ? { ...o, ...patch } : o)));
  const opt = (prefix: string, values: readonly string[]) => values.map((v) => ({ value: v, label: i18n.has(`${prefix}.${v}`) ? t(`${prefix}.${v}`) : v }));

  return (
    <Stack gap="sm" data-testid="dataset-form">
      <Title order={4}>{editing ? t('telas.dataset.editar', { key }) : t('telas.dataset.novo')}</Title>
      <Group grow>
        <TextInput size="xs" label={t('telas.dataset.chave')} required disabled={editing} value={key}
          description={editing ? undefined : t('telas.dataset.chave-dica')} onChange={(e) => setKey(e.currentTarget.value.trim())} />
        <TextInput size="xs" label={t('telas.dataset.nome')} required value={name} onChange={(e) => setName(e.currentTarget.value)} />
      </Group>
      <Select size="xs" label={t('telas.dataset.tipo')} allowDeselect={false} value={type} data={opt('telas.dataset.tipo', FORM_TYPES)}
        onChange={(v) => v && setType(v)} />

      <Title order={6}>{t('telas.dataset.escopo')}</Title>
      <Group grow align="flex-start">
        <Select size="xs" label={t('telas.dataset.tenant')} allowDeselect={false} value={tenant} data={opt('telas.dataset.tenant', ['required', 'none'])}
          onChange={(v) => v && setTenant(v)} />
        <Select size="xs" label={t('telas.dataset.usuario')} allowDeselect={false} value={user} data={opt('telas.dataset.usuario', ['none', 'by-attribute'])}
          onChange={(v) => v && setUser(v)} />
      </Group>
      {user === 'by-attribute' && (
        <TextInput size="xs" label={t('telas.dataset.atributo')} description={t('telas.dataset.atributo-dica')} value={attribute}
          onChange={(e) => setAttribute(e.currentTarget.value.trim())} />
      )}
      <TagsInput size="xs" label={t('telas.dataset.papeis-livres')} description={t('telas.dataset.papeis-livres-dica')} value={bypass} onChange={setBypass} />

      <Title order={6}>{t('telas.dataset.definicao')}</Title>
      {type === 'sql' && (
        <>
          <Select size="xs" label={t('telas.dataset.conexao')} required value={connection || null}
            data={connections.filter((c) => c.kind === 'jdbc').map((c) => ({ value: c.key, label: `${c.key}${c.dialect ? ` · ${c.dialect}` : ''}` }))}
            nothingFoundMessage={t('telas.dataset.sem-conexoes')} onChange={(v) => setConnection(v ?? '')} />
          <Textarea size="xs" label="SQL" required autosize minRows={6} maxRows={20} value={sql}
            description={t('telas.dataset.sql-dica')} styles={{ input: { fontFamily: 'monospace' } }}
            onChange={(e) => setSql(e.currentTarget.value)} />
        </>
      )}
      {type === 'provider' && (
        <TextInput size="xs" label={t('telas.dataset.provedor')} required description={t('telas.dataset.provedor-dica')} value={provider}
          onChange={(e) => setProvider(e.currentTarget.value.trim())} />
      )}
      {type === 'static' && (
        <Textarea size="xs" label={t('telas.dataset.linhas')} required autosize minRows={4} maxRows={16} value={rows} error={rowsError}
          styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setRows(e.currentTarget.value)} />
      )}

      <Group justify="space-between"><Title order={6}>{t('telas.dataset.parametros')}</Title>
        <Button size="compact-xs" variant="default" onClick={() => setParams((l) => [...l, { name: '', type: 'string' }])}>{t('telas.dataset.adicionar-parametro')}</Button>
      </Group>
      {params.length === 0 && <Text size="xs" c="dimmed">{t('telas.dataset.sem-parametros')}</Text>}
      {params.map((p, i) => (
        <Group key={i} gap="xs" align="flex-end" wrap="nowrap" data-param={i}>
          <TextInput size="xs" style={{ flex: 1 }} label={t('telas.dataset.parametro-nome', { n: i + 1 })} value={p.name}
            onChange={(e) => setParam(i, { name: e.currentTarget.value.trim() })} />
          <Select size="xs" w={130} label={t('telas.dataset.parametro-tipo', { n: i + 1 })} allowDeselect={false} value={p.type}
            data={[...PARAM_TYPES]} onChange={(v) => v && setParam(i, { type: v })} />
          <Checkbox size="sm" mb={6} label={t('telas.dataset.obrigatorio')} checked={!!p.required} onChange={(e) => setParam(i, { required: e.currentTarget.checked })} />
          <ActionIcon variant="subtle" mb={4} aria-label={t('telas.dataset.remover-parametro', { n: i + 1 })}
            onClick={() => setParams((l) => l.filter((_, j) => j !== i))}><span aria-hidden>✕</span></ActionIcon>
        </Group>
      ))}

      <Group justify="space-between"><Title order={6}>{t('telas.dataset.saida')}</Title>
        <Button size="compact-xs" variant="default" onClick={() => setOutput((l) => [...l, { field: '' }])}>{t('telas.dataset.adicionar-campo')}</Button>
      </Group>
      {output.length === 0 && <Text size="xs" c="dimmed">{t('telas.dataset.sem-saida')}</Text>}
      {output.map((o, i) => (
        <Group key={i} gap="xs" align="flex-end" wrap="nowrap" data-output={i}>
          <TextInput size="xs" style={{ flex: 1 }} label={t('telas.dataset.campo', { n: i + 1 })} value={o.field} onChange={(e) => setOut(i, { field: e.currentTarget.value.trim() })} />
          <Select size="xs" w={110} label={t('telas.dataset.campo-tipo', { n: i + 1 })} clearable value={o.type ?? null} data={[...OUTPUT_TYPES]}
            onChange={(v) => setOut(i, { type: v ?? undefined })} />
          <Select size="xs" w={120} label={t('telas.dataset.campo-papel', { n: i + 1 })} clearable value={o.role ?? null} data={opt('telas.dataset.papel', ROLES)}
            onChange={(v) => setOut(i, { role: v ?? undefined })} />
          <TextInput size="xs" w={80} label={t('telas.dataset.campo-unidade', { n: i + 1 })} value={o.unit ?? ''} onChange={(e) => setOut(i, { unit: e.currentTarget.value.trim() })} />
          <ActionIcon variant="subtle" mb={4} aria-label={t('telas.dataset.remover-campo', { n: i + 1 })}
            onClick={() => setOutput((l) => l.filter((_, j) => j !== i))}><span aria-hidden>✕</span></ActionIcon>
        </Group>
      ))}

      <Title order={6}>{t('telas.dataset.limites')}</Title>
      <Group grow>
        <NumberInput size="xs" min={0} label={t('telas.dataset.cache')} value={ttl} onChange={(v) => setTtl(typeof v === 'number' ? v : '')} />
        <NumberInput size="xs" min={1} label={t('telas.dataset.max-linhas')} value={maxRows} onChange={(v) => setMaxRows(typeof v === 'number' ? v : '')} />
        <NumberInput size="xs" min={1} label={t('telas.dataset.tempo')} value={timeout} onChange={(v) => setTimeoutS(typeof v === 'number' ? v : '')} />
      </Group>
      <Text size="xs" c="dimmed">{t('telas.dataset.limites-dica')}</Text>

      <Erro error={error} />
      <Group justify="flex-end">
        <Button size="xs" variant="default" onClick={onCancel}>{t('editor.cancelar')}</Button>
        <Button size="xs" color={strong} autoContrast loading={busy} disabled={!key || !name || rowsError !== null} data-testid="save-dataset"
          onClick={() => void save()}>{t('editor.salvar')}</Button>
      </Group>
    </Stack>
  );
}
