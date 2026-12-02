// Formulário de dataset (tarefa 7.2; RFC-002, seções 2 e 3): tipos `sql`, `provider`, `static`, `http` e
// `stream`. O núcleo valida e devolve as violações; aqui só se monta o documento. SQL, caminho da API e tópico
// são texto que vai para o servidor; nada disso volta ao visualizador.
import { useState } from 'react';
import { ActionIcon, Button, Checkbox, Group, NumberInput, Select, Stack, TagsInput, Text, TextInput, Textarea, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ConnectionInfo, DatasetDocument } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { Erro } from './Erro';
import { PreviaDeDataset } from './PreviaDeDataset';

/** Tipos de dataset que o formulário cria (RFC-002, seção 3). */
export const FORM_TYPES = ['sql', 'http', 'stream', 'provider', 'static'] as const;

/** Texto JSON de um campo do formulário: valor lido ou erro; vazio vale `vazio`. */
function lerJson(texto: string, vazio: unknown): { valor: unknown; erro: boolean } {
  if (!texto.trim()) return { valor: vazio, erro: false };
  try { return { valor: JSON.parse(texto), erro: false }; } catch { return { valor: vazio, erro: true }; }
}
const objeto = (v: unknown) => v !== null && typeof v === 'object' && !Array.isArray(v);
const texto = (v: unknown) => (v === undefined || v === null ? '' : JSON.stringify(v, null, 2));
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
  // http (RFC-002, seção 3.1) e stream (seção 3.2).
  const def = (initial?.definition ?? {}) as Record<string, unknown>;
  const [method, setMethod] = useState(typeof def.method === 'string' ? def.method : 'GET');
  const [path, setPath] = useState(typeof def.path === 'string' ? def.path : '');
  const [topic, setTopic] = useState(typeof def.topic === 'string' ? def.topic : '');
  const [headers, setHeaders] = useState(texto(def.headers));
  const [body, setBody] = useState(texto(def.body));
  const [resultPath, setResultPath] = useState(typeof def.resultPath === 'string' ? def.resultPath : '$');
  const [fields, setFields] = useState(texto(def.fields));
  const [mode, setMode] = useState(typeof def.mode === 'string' ? def.mode : 'replace');
  const [win, setWin] = useState<number | ''>(typeof def.window === 'number' ? def.window : 60);
  const [tenantField, setTenantField] = useState(typeof def.tenantField === 'string' ? def.tenantField : '$.tenant');
  const attrFields = (objeto(def.attributeFields) ? def.attributeFields : {}) as Record<string, string>;
  const [attrField, setAttrField] = useState(Object.values(attrFields)[0] ?? '');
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

  // Conexão do stream: o tipo dela diz se o dataset usa tópico (MQTT) ou caminho (WebSocket).
  const streamKind = connections.find((c) => c.key === connection)?.kind;
  const hj = lerJson(headers, undefined);
  const bj = lerJson(body, undefined);
  const fj = lerJson(fields, undefined);
  const jsonErro = (j: { valor: unknown; erro: boolean }) => (j.erro || (j.valor !== undefined && !objeto(j.valor)) ? t('telas.dataset.json-objeto') : null);
  const headersErro = type === 'http' ? jsonErro(hj) : null;
  const bodyErro = type === 'http' && method === 'POST' && bj.erro ? t('telas.dataset.linhas-json') : null;
  const fieldsErro = type === 'http' || type === 'stream' ? jsonErro(fj) : null;

  const build = (): DatasetDocument => {
    const definition: Record<string, unknown> = type === 'sql' ? { sql } : type === 'provider' ? { provider }
      : type === 'http' ? compact({ method, path, headers: hj.valor, body: method === 'POST' ? bj.valor : undefined, resultPath, fields: fj.valor })
      : type === 'stream' ? compact({
        ...(streamKind === 'websocket' ? { path } : { topic }), format: 'json', mode, window: mode === 'append' ? win : undefined,
        tenantField: tenant === 'required' ? tenantField : undefined,
        attributeFields: user === 'by-attribute' && attribute ? { [attribute]: attrField } : undefined, fields: fj.valor })
      : { rows: parsedRows };
    const doc: DatasetDocument = {
      ...(initial ?? {}),
      key, name, type,
      scope: compact({ tenant, user, attribute: user === 'by-attribute' ? attribute : undefined, bypassRoles: bypass.length ? bypass : undefined }),
      params: params.map((p) => compact({ ...p, required: p.required || undefined })),
      output: output.map((o) => compact(o)),
      definition,
    };
    if (type === 'sql' || type === 'http' || type === 'stream') doc.connection = connection; else delete doc.connection;
    // Dataset de tempo real não tem parâmetros de autor (ADR-011, adendo).
    if (type === 'stream') doc.params = [];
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
        <TextInput size="xs" label={t('telas.dataset.atributo')}
          description={t(type === 'http' ? 'telas.dataset.atributo-dica-http' : type === 'stream' ? 'telas.dataset.atributo-dica-stream' : 'telas.dataset.atributo-dica')}
          value={attribute} onChange={(e) => setAttribute(e.currentTarget.value.trim())} />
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
      {type === 'http' && (
        <>
          <Select size="xs" label={t('telas.dataset.conexao')} required value={connection || null}
            data={connections.filter((c) => c.kind === 'http').map((c) => ({ value: c.key, label: `${c.key} · ${c.url}` }))}
            nothingFoundMessage={t('telas.dataset.sem-conexoes')} onChange={(v) => setConnection(v ?? '')} />
          <Group gap="xs" align="flex-start" wrap="nowrap">
            <Select size="xs" w={100} label={t('telas.dataset.metodo')} allowDeselect={false} value={method} data={['GET', 'POST']}
              onChange={(v) => v && setMethod(v)} />
            <TextInput size="xs" style={{ flex: 1 }} label={t('telas.dataset.caminho')} required value={path} description={t('telas.dataset.caminho-dica')}
              styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setPath(e.currentTarget.value.trim())} />
          </Group>
          <Textarea size="xs" label={t('telas.dataset.cabecalhos')} autosize minRows={2} maxRows={8} value={headers} error={headersErro}
            placeholder='{ "X-Empresa": "{{tenantId}}" }' styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setHeaders(e.currentTarget.value)} />
          {method === 'POST' && (
            <Textarea size="xs" label={t('telas.dataset.corpo')} autosize minRows={3} maxRows={12} value={body} error={bodyErro}
              styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setBody(e.currentTarget.value)} />
          )}
          <TextInput size="xs" label={t('telas.dataset.result-path')} description={t('telas.dataset.result-path-dica')} value={resultPath}
            styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setResultPath(e.currentTarget.value.trim())} />
          <Text size="xs" c="dimmed">{t('telas.dataset.http-dica')}</Text>
        </>
      )}
      {type === 'stream' && (
        <>
          <Select size="xs" label={t('telas.dataset.conexao')} required value={connection || null}
            data={connections.filter((c) => c.kind === 'mqtt' || c.kind === 'websocket').map((c) => ({ value: c.key, label: `${c.key} · ${c.kind}` }))}
            nothingFoundMessage={t('telas.dataset.sem-conexoes')} onChange={(v) => setConnection(v ?? '')} />
          {streamKind === 'websocket'
            ? <TextInput size="xs" label={t('telas.dataset.caminho')} required value={path} styles={{ input: { fontFamily: 'monospace' } }}
                onChange={(e) => setPath(e.currentTarget.value.trim())} />
            : <TextInput size="xs" label={t('telas.dataset.topico')} required value={topic} description={t('telas.dataset.topico-dica')}
                styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setTopic(e.currentTarget.value.trim())} />}
          <Group gap="xs" align="flex-start" grow>
            <Select size="xs" label={t('telas.dataset.modo')} allowDeselect={false} value={mode} data={opt('telas.dataset.modo', ['replace', 'append'])}
              onChange={(v) => v && setMode(v)} />
            {mode === 'append' && (
              <NumberInput size="xs" min={1} max={1000} label={t('telas.dataset.janela')} value={win} onChange={(v) => setWin(typeof v === 'number' ? v : '')} />
            )}
          </Group>
          {tenant === 'required' && (
            <TextInput size="xs" label={t('telas.dataset.campo-tenant')} required description={t('telas.dataset.campo-tenant-dica')} value={tenantField}
              styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setTenantField(e.currentTarget.value.trim())} />
          )}
          {user === 'by-attribute' && attribute && (
            <TextInput size="xs" label={t('telas.dataset.campo-atributo', { attribute })} required value={attrField}
              styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setAttrField(e.currentTarget.value.trim())} />
          )}
        </>
      )}
      {(type === 'http' || type === 'stream') && (
        <Textarea size="xs" label={t('telas.dataset.mapeamento')} description={t('telas.dataset.mapeamento-dica')} autosize minRows={2} maxRows={10}
          value={fields} error={fieldsErro} placeholder='{ "vendedor": "$.vendedor.nome", "total": "$.valor" }'
          styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setFields(e.currentTarget.value)} />
      )}
      {type === 'provider' && (
        <TextInput size="xs" label={t('telas.dataset.provedor')} required description={t('telas.dataset.provedor-dica')} value={provider}
          onChange={(e) => setProvider(e.currentTarget.value.trim())} />
      )}
      {type === 'static' && (
        <Textarea size="xs" label={t('telas.dataset.linhas')} required autosize minRows={4} maxRows={16} value={rows} error={rowsError}
          styles={{ input: { fontFamily: 'monospace' } }} onChange={(e) => setRows(e.currentTarget.value)} />
      )}

      {type !== 'stream' && <>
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
      </>}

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

      {/* Prévia da versão gravada (RFC-002, seção 4.1). */}
      {editing && initial && <PreviaDeDataset dataset={initial.key} type={initial.type} />}

      <Erro error={error} />
      <Group justify="flex-end">
        <Button size="xs" variant="default" onClick={onCancel}>{t('editor.cancelar')}</Button>
        <Button size="xs" color={strong} autoContrast loading={busy} disabled={!key || !name || rowsError !== null || headersErro !== null || bodyErro !== null || fieldsErro !== null} data-testid="save-dataset"
          onClick={() => void save()}>{t('editor.salvar')}</Button>
      </Group>
    </Stack>
  );
}
